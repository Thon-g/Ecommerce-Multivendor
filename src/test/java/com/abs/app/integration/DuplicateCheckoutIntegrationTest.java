package com.abs.app.integration;

import com.abs.app.application.order.command.CheckoutCommand;
import com.abs.app.application.order.command.CheckoutCommandHandler;
import com.abs.app.application.order.dto.PaymentOrderResponseDto;
import com.abs.app.common.exception.BusinessException;
import com.abs.app.common.exception.DuplicateResourceException;
import com.abs.app.domain.entity.*;
import com.abs.app.domain.entity.enums.SellerStatus;
import com.abs.app.domain.service.StockCacheService;
import com.abs.app.infrastructure.persistence.jpa.*;
import lombok.extern.slf4j.Slf4j;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

@Slf4j
public class DuplicateCheckoutIntegrationTest extends BaseIntegrationTest {

    @Autowired
    private CheckoutCommandHandler checkoutCommandHandler;

    @Autowired
    private StockCacheService stockCacheService;

    @Autowired
    private UserJpaRepository userRepository;

    @Autowired
    private AddressJpaRepository addressRepository;

    @Autowired
    private CartJpaRepository cartRepository;

    @Autowired
    private CartItemJpaRepository cartItemRepository;

    @Autowired
    private ProductJpaRepository productRepository;

    @Autowired
    private ProductSkuJpaRepository productSkuRepository;

    @Autowired
    private CategoryJpaRepository categoryRepository;

    @Autowired
    private SellerJpaRepository sellerRepository;

    @Autowired
    private OrderJpaRepository orderRepository;

    @Autowired
    private OrderItemJpaRepository orderItemRepository;

    @Autowired
    private PaymentOrderJpaRepository paymentOrderRepository;

    private String buyerUserId;
    private Long buyerAddressId;
    private Long testSkuId;

    @BeforeEach
    void setUp() {
        paymentOrderRepository.deleteAll();
        orderItemRepository.deleteAllInBatch();
        cartItemRepository.deleteAllInBatch();
        cartRepository.deleteAllInBatch();
        orderRepository.deleteAllInBatch();
        productSkuRepository.deleteAllInBatch();
        productRepository.deleteAllInBatch();
        sellerRepository.deleteAllInBatch();
        categoryRepository.deleteAllInBatch();
        addressRepository.deleteAllInBatch();
        userRepository.deleteAllInBatch();

        Category category = new Category();
        category.setId("cat-dup");
        category.setCategoryId("cat-dup");
        category.setName("Electronics");
        category.setCommissionRate(10.0);
        category = categoryRepository.save(category);

        User sellerUser = new User();
        sellerUser.setUserId("seller-dup-1");
        sellerUser.setUserName("sellerdup1");
        sellerUser.setEmail("sellerdup@test.com");
        sellerUser.setPassword("pass");
        sellerUser.setCreatedAt(LocalDateTime.now());
        sellerUser.setUpdateAt(LocalDateTime.now());
        sellerUser = userRepository.save(sellerUser);

        Seller seller = new Seller();
        seller.setSellerId("seller-dup-1");
        seller.setShopName("Official Store");
        seller.setStatus(SellerStatus.ACTIVE);
        seller.setUser(sellerUser);
        seller = sellerRepository.save(seller);

        Product product = new Product();
        product.setId("product-dup-1");
        product.setTitle("Mechanical Keyboard");
        product.setCategory(category);
        product.setSeller(seller);
        product.setMrpPrice(1500);
        product.setSellingPrice(1000);
        product.setCreateAt(LocalDateTime.now());
        product = productRepository.save(product);

        ProductSku sku = new ProductSku();
        sku.setProduct(product);
        sku.setQuantity(20);
        sku.setSkuCode("SKU-KB-01");
        sku = productSkuRepository.save(sku);
        this.testSkuId = sku.getId();
        stockCacheService.syncStock(this.testSkuId, 20);

        Address address = new Address();
        address.setName("Buyer Home");
        address.setLocality("District 1");
        address.setAddress("456 Nguyen Hue");
        address.setCity("HCMC");
        address.setState("HCMC");
        address.setPinCode("700000");
        address.setPhone("0909123456");
        address = addressRepository.save(address);
        this.buyerAddressId = address.getId();

        this.buyerUserId = "buyer-" + UUID.randomUUID();
        User buyer = new User();
        buyer.setUserId(this.buyerUserId);
        buyer.setUserName("buyerdup");
        buyer.setEmail("buyerdup@test.com");
        buyer.setPassword("pass");
        buyer.setCreatedAt(LocalDateTime.now());
        buyer.setUpdateAt(LocalDateTime.now());
        buyer.setAddresses(new java.util.HashSet<>(Collections.singletonList(address)));
        buyer = userRepository.save(buyer);

        Cart cart = new Cart();
        cart.setUser(buyer);
        cart.setTotalItem(2);
        cart = cartRepository.save(cart);

        CartItem cartItem = new CartItem();
        cartItem.setCart(cart);
        cartItem.setProduct(product);
        cartItem.setSku(sku);
        cartItem.setQuantity(2);
        cartItem.setSellingPrice(1000);
        cartItem.setMrpPrice(1500);
        cartItem.setUserId(this.buyerUserId);
        cartItemRepository.save(cartItem);
    }

    @Test
    void testSameUserConcurrentCheckout_ShouldCreateOnlyOneOrderAndDeductStockOnce() throws InterruptedException {
        int threads = 10;
        ExecutorService executor = Executors.newFixedThreadPool(threads);
        CountDownLatch readyLatch = new CountDownLatch(threads);
        CountDownLatch startLatch = new CountDownLatch(1);
        CountDownLatch doneLatch = new CountDownLatch(threads);

        AtomicInteger successCount = new AtomicInteger(0);
        AtomicInteger expectedBlockedCount = new AtomicInteger(0);

        for (int i = 0; i < threads; i++) {
            final int threadIndex = i;
            final String uniqueKey = "spam-key-" + i + "-" + UUID.randomUUID();
            executor.submit(() -> {
                try {
                    readyLatch.countDown();
                    startLatch.await();

                    PaymentOrderResponseDto response = checkoutCommandHandler.handle(
                            new CheckoutCommand(buyerUserId, buyerAddressId, uniqueKey)
                    );
                    log.info("[Spam Test][Thread-{}] SUCCESS -> paymentOrderId={}, amount={}",
                            threadIndex, response.getId(), response.getAmount());
                    successCount.incrementAndGet();
                } catch (DuplicateResourceException | BusinessException e) {
                    log.info("[Spam Test][Thread-{}] BLOCKED ({}) -> {}",
                            threadIndex, e.getClass().getSimpleName(), e.getMessage());
                    expectedBlockedCount.incrementAndGet();
                } catch (Exception e) {
                    log.error("[Spam Test][Thread-{}] UNEXPECTED ({}) -> {}",
                            threadIndex, e.getClass().getSimpleName(), e.getMessage());
                } finally {
                    doneLatch.countDown();
                }
            });
        }

        readyLatch.await();
        startLatch.countDown();
        doneLatch.await();
        executor.shutdown();

        assertEquals(1, successCount.get(), "Exactly 1 checkout request from the same user must succeed");
        assertEquals(threads - 1, expectedBlockedCount.get(), "Remaining concurrent requests must be rejected cleanly");
        assertEquals(1L, orderRepository.count(), "Only 1 Order row should exist in MySQL");
        assertEquals(1L, paymentOrderRepository.count(), "Only 1 PaymentOrder row should exist in MySQL");

        ProductSku updatedSku = productSkuRepository.findById(testSkuId).orElseThrow();
        assertEquals(18, updatedSku.getQuantity(), "Stock must only be deducted once (20 -> 18)");
    }

    @Test
    void testIdempotencyKeyRetry_ShouldReturnSamePaymentOrderWithoutDuplicateOrder() {
        String idempotencyKey = "idem-retry-" + UUID.randomUUID();

        PaymentOrderResponseDto firstResponse = checkoutCommandHandler.handle(
                new CheckoutCommand(buyerUserId, buyerAddressId, idempotencyKey)
        );
        assertNotNull(firstResponse);
        assertNotNull(firstResponse.getId());
        assertEquals(2000L, firstResponse.getAmount());

        List<PaymentOrderResponseDto> retryResponses = new ArrayList<>();
        for (int i = 0; i < 3; i++) {
            retryResponses.add(checkoutCommandHandler.handle(
                    new CheckoutCommand(buyerUserId, buyerAddressId, idempotencyKey)
            ));
        }

        for (PaymentOrderResponseDto retryResponse : retryResponses) {
            assertEquals(firstResponse.getId(), retryResponse.getId(), "Retry must return exact same PaymentOrder ID");
            assertEquals(firstResponse.getAmount(), retryResponse.getAmount());
        }

        assertEquals(1L, orderRepository.count(), "Retries with same Idempotency-Key must not create duplicate orders");
        assertEquals(1L, paymentOrderRepository.count(), "Retries with same Idempotency-Key must not create duplicate payment orders");

        ProductSku updatedSku = productSkuRepository.findById(testSkuId).orElseThrow();
        assertEquals(18, updatedSku.getQuantity(), "Stock must only be deducted once across retries (20 -> 18)");
    }
}
