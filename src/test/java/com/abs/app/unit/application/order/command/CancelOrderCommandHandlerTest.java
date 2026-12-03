package com.abs.app.unit.application.order.command;

import com.abs.app.application.order.command.CancelOrderCommand;
import com.abs.app.application.order.command.CancelOrderCommandHandler;
import com.abs.app.common.constant.OrderConstant;
import com.abs.app.common.exception.BusinessException;
import com.abs.app.domain.entity.Order;
import com.abs.app.domain.entity.OrderItem;
import com.abs.app.domain.entity.ProductSku;
import com.abs.app.domain.entity.Seller;
import com.abs.app.domain.entity.enums.OrderStatus;
import com.abs.app.domain.repository.OrderRepository;
import com.abs.app.domain.repository.ProductSkuRepository;
import com.abs.app.domain.repository.SellerRepository;
import com.abs.app.domain.service.StockCacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CancelOrderCommandHandlerTest {

    @Mock
    private OrderRepository orderRepository;

    @Mock
    private ProductSkuRepository productSkuRepository;

    @Mock
    private SellerRepository sellerRepository;

    @Mock
    private StockCacheService stockCacheService;

    @InjectMocks
    private CancelOrderCommandHandler cancelOrderCommandHandler;

    private Order order;
    private Seller seller;
    private ProductSku sku;

    @BeforeEach
    void setUp() {
        seller = new Seller();
        seller.setSellerId("seller-1");

        sku = new ProductSku();
        sku.setId(10L);
        sku.setQuantity(5);

        order = new Order();
        order.setOrderId("ORD-1");
        order.setSellerId("seller-1");
        order.setOrderStatus(OrderStatus.PLACED);

        OrderItem orderItem = new OrderItem();
        orderItem.setOrder(order);
        orderItem.setSku(sku);
        orderItem.setQuantity(3);
        order.setOrderItems(List.of(orderItem));
    }

    @Test
    void handle_ValidOrder_ShouldRestoreDbStockAndSyncRedisCache() {
        CancelOrderCommand command = new CancelOrderCommand("ORD-1", "seller-user-1", "Out of stock");

        when(orderRepository.findById("ORD-1")).thenReturn(Optional.of(order));
        when(sellerRepository.findByUserId("seller-user-1")).thenReturn(Optional.of(seller));
        when(productSkuRepository.findByIdWithLock(10L)).thenReturn(Optional.of(sku));

        cancelOrderCommandHandler.handle(command);

        assertEquals(OrderStatus.CANCELLED, order.getOrderStatus());
        assertEquals("Out of stock", order.getCancelReason());
        assertEquals(8, sku.getQuantity());
        verify(productSkuRepository).save(sku);
        verify(orderRepository).save(order);
        verify(stockCacheService).syncStock(10L, 8);
    }

    @Test
    void handle_AlreadyCancelledOrder_ShouldThrowWithoutSyncingStock() {
        order.setOrderStatus(OrderStatus.CANCELLED);
        CancelOrderCommand command = new CancelOrderCommand("ORD-1", "seller-user-1", "Duplicate cancel");

        when(orderRepository.findById("ORD-1")).thenReturn(Optional.of(order));
        when(sellerRepository.findByUserId("seller-user-1")).thenReturn(Optional.of(seller));

        BusinessException ex = assertThrows(BusinessException.class, () -> cancelOrderCommandHandler.handle(command));
        assertEquals(OrderConstant.ORDER_ALREADY_CANCELLED, ex.getMessage());

        verify(productSkuRepository, never()).findByIdWithLock(anyLong());
        verify(stockCacheService, never()).syncStock(anyLong(), anyInt());
    }

    @Test
    void handle_ShippedOrder_ShouldThrowWithoutSyncingStock() {
        order.setOrderStatus(OrderStatus.SHIPPED);
        CancelOrderCommand command = new CancelOrderCommand("ORD-1", "seller-user-1", "Too late");

        when(orderRepository.findById("ORD-1")).thenReturn(Optional.of(order));
        when(sellerRepository.findByUserId("seller-user-1")).thenReturn(Optional.of(seller));

        BusinessException ex = assertThrows(BusinessException.class, () -> cancelOrderCommandHandler.handle(command));
        assertEquals(OrderConstant.ORDER_CANCEL_SHIPPED, ex.getMessage());

        verify(productSkuRepository, never()).findByIdWithLock(anyLong());
        verify(stockCacheService, never()).syncStock(anyLong(), anyInt());
    }
}
