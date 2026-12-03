# Ecommerce Multivendor System - Backend API

A production-ready, highly modular RESTful backend platform for a multi-vendor e-commerce marketplace built with **Spring Boot 3.x**, following **Clean Architecture** and **CQRS (Command Query Responsibility Segregation)** principles, and enhanced with an **AI Shopping Assistant (LLM + RAG)**.

---

## 🛠️ Tech Stack & Dependencies

| Layer | Technology | Details |
|---|---|---|
| **Language** | Java 17 | LTS version |
| **Framework** | Spring Boot 3.2.x | Core backend framework |
| **Security & Auth** | Spring Security 6, JJWT | Dual auth: HttpOnly Cookie (`accessToken`) & Bearer Token |
| **Database** | MySQL 8.x | Relational database (InnoDB) |
| **Caching & Session** | Redis 7.x | Token blacklist, stock Lua scripts, checkout lock (30s TTL), idempotency cache (24h TTL), guest chat memory (24h TTL) |
| **AI & RAG Engine** | Spring AI (`1.0.0-M1`) | Decoupled Chat LLM (`Gemini 2.5 Flash` / `Ollama Llama3`) & Embedding (`nomic-embed-text` / Gemini) |
| **Vector Database** | Chroma DB (`0.5.x`) | Semantic search across active products and categories |
| **ORM / Persistence** | Spring Data JPA / Hibernate | Repository & Adapter pattern |
| **Build & Dependency** | Apache Maven | Project build tool |
| **Testing** | JUnit 5, Mockito, AssertJ | Comprehensive Unit tests across application & infrastructure layers |
| **Integration Testing** | Testcontainers | Real MySQL Docker container testing |
| **API Testing** | Postman | End-to-end Postman collection with automated assertions |

---

## 🏛️ System Architecture

The application adopts **Clean Architecture** combined with **CQRS-lite** to decouple write (Command) and read (Query) operations, maintaining high cohesion and strict dependency inversion:

```
src/main/java/com/abs/app/
├── presentation/controller/   <- HTTP REST Controllers (Thin presentation layer)
│   ├── admin/                 <- Admin endpoints (reports, users, categories, banners, deals, sellers, ai sync)
│   ├── auth/                  <- Authentication & password management
│   ├── chat/                  <- AI shopping assistant (hybrid guest/user chat, sessions, guest migration)
│   ├── publicapi/             <- Public endpoints (home data, products, categories, reviews)
│   ├── seller/                <- Seller portal (profile, products, orders, reports)
│   └── user/                  <- Customer portal (cart, orders, addresses, info, reviews, wishlist)
├── application/               <- Use Case layer (CQRS commands, queries, handlers, feature-scoped DTOs)
├── domain/                    <- Core Business domain (Entities, Enums, Domain Models, Services & Ports)
├── infrastructure/            <- Adapters (AI providers, Vector Search, Redis memory, JPA, Mappers, Security)
├── config/                    <- Spring Boot configurations (Security, Redis Lua scripts, WebMVC, AI/Chroma)
└── common/                    <- Cross-cutting concerns (Constants, Exceptions, Response wrappers, Utils)
```

### Architectural Principles Enforced:
1. **CQRS (Command Query Responsibility Segregation):** Dedicated Command and Query objects with separate Handlers per feature (`command/`, `query/`, `dto/`).
2. **Zero Magic Strings:** All system messages, error texts, and validation messages reside in centralized `Constant` classes.
3. **Clean DTOs:** Every DTO represents a distinct business slice (e.g. `SellerOwnerDto`, `SellerBusinessDto`, `ProductCardDto`, `CategoryCardDto`). No manual constructors when Lombok annotations are used.
4. **Strict Dependency Rule (Ports & Adapters):** `domain/` defines pure interfaces (`AiChatService`, `AiSearchService`, `AiDataSyncService`, `ChatMemoryService`, `ChatPromptService`, `CheckoutLockService`, `IdempotencyCacheService`) and `domain/model/` value objects; `infrastructure/` owns external API clients, Spring AI / Chroma integrations, Redis adapters (`RedisCheckoutLockService`, `RedisIdempotencyCacheService`), and mappers (`ChatMapper`, `VectorDocumentMapper`).
5. **Platform Safety:** Strict domain service barriers preventing inactive sellers from participating in marketplace transactions or AI recommendations.

---

## 🌐 API Overview & Endpoints

All endpoints are served under the context path: **`http://localhost:8080/api`**.

For detailed request payloads, validation annotations, and response schemas, refer to [`docs/api_endpoints.md`](docs/api_endpoints.md).

### 1. Authentication (`/api/auth`)
| Method | Endpoint | Description | Access |
|---|---|---|---|
| `POST` | `/api/auth/register` | Register customer account | Public |
| `POST` | `/api/auth/login` | Login (issues HttpOnly JWT cookie & Bearer token) | Public |
| `POST` | `/api/auth/send-otp` | Request email verification OTP | Public |
| `POST` | `/api/auth/verify-otp` | Verify OTP for account activation | Public |
| `POST` | `/api/auth/change-password` | Change account password | Authenticated |
| `POST` | `/api/auth/forgot-password` | Send password reset token to email | Public |
| `POST` | `/api/auth/reset-password` | Set new password with reset token | Public |
| `POST` | `/api/auth/refresh-token` | Rotate and refresh access token | Public (Cookie) |
| `POST` | `/api/auth/logout` | Logout current session | Public |
| `POST` | `/api/auth/logout-all` | Invalidate all active sessions via Redis | Authenticated |

### 2. Admin Portal (`/api/admin/...`)
*Requires `hasRole('ADMIN')`*

| Group | Method | Endpoint | Description |
|---|---|---|---|
| **Reports** | `GET` | `/api/admin/reports/dashboard` | Platform financial summary (earnings, sales, refunds, tax, orders, sellers, users) |
| | `GET` | `/api/admin/reports/transactions` | System-wide transaction audit log (paged) |
| **Users** | `GET` | `/api/admin/users` | List users with keyword search & status filter (`ACTIVE`, `BANNED`) |
| | `GET` | `/api/admin/users/{userId}` | Detailed user account profile with roles and addresses |
| | `PATCH` | `/api/admin/users/{userId}/status` | Ban or reactivate user account (cascades to seller status) |
| **Categories** | `GET` | `/api/admin/categories` | Paged category list with level filter |
| | `GET` | `/api/admin/categories/tree` | Hierarchical category tree for UI menus |
| | `GET` | `/api/admin/categories/{id}` | Category detail with parent and subcategories |
| | `POST` | `/api/admin/categories` | Create category with marketplace `commissionRate` (%) |
| | `PUT` | `/api/admin/categories/{id}` | Update category name and commission rate |
| | `DELETE` | `/api/admin/categories/{id}` | Safe deletion (blocked if category contains products/subcategories) |
| **Banners** | `GET` | `/api/admin/home-categories` | List banners filtered by section (`GRID`, `SHOP_BY_CATEGORIES`, etc.) |
| | `POST` | `/api/admin/home-categories` | Create banner with image upload (`multipart/form-data`) |
| | `PUT` | `/api/admin/home-categories/{id}` | Update banner info and optional new image |
| | `DELETE` | `/api/admin/home-categories/{id}` | Delete homepage banner section |
| **Deals** | `GET` | `/api/admin/deals` | List all homepage promotional deals |
| | `POST` | `/api/admin/deals` | Create deal with discount percentage on a banner category |
| | `DELETE` | `/api/admin/deals/{id}` | Delete promotional deal |
| **Sellers & KYC** | `GET` | `/api/admin/sellers` | List sellers with multi-field search and status filter |
| | `GET` | `/api/admin/sellers/{sellerId}` | **Full KYC Dossier**: Owner info, legal business details, bank details, pickup address, report |
| | `GET` | `/api/admin/sellers/{sellerId}/report` | Standalone seller financial and order metrics |
| | `GET` | `/api/admin/sellers/{sellerId}/products` | Inspect all products belonging to a seller |
| | `PATCH` | `/api/admin/sellers/{sellerId}/status` | Approve KYC (`ACTIVE`), suspend (`SUSPENDED`), reactivate (`ACTIVE`), ban (`BANNED`) |
| **AI Knowledge Sync** | `POST` | `/api/admin/ai/sync-all` | Sync active in-stock products and categories into Vector Store |
| | `POST` | `/api/admin/ai/sync-products` | Sync active in-stock products into Vector Store |
| | `POST` | `/api/admin/ai/sync-categories` | Sync categories into Vector Store |

### 3. Seller Portal (`/api/seller/...`)
| Group | Method | Endpoint | Description | Access |
|---|---|---|---|---|
| **Profile** | `POST` | `/api/seller/register` | Register new seller shop (starts in `PENDING_VERIFICATION`) | `CUSTOMER` |
| | `GET` | `/api/seller/current` | Get authenticated seller profile | `SELLER` |
| | `PUT` | `/api/seller/update` | Full profile update (business, bank, pickup address) | `SELLER` |
| | `PATCH` | `/api/seller/profile` | Update business details only | `SELLER` |
| | `PATCH` | `/api/seller/bank` | Update banking payout details only | `SELLER` |
| | `PATCH` | `/api/seller/address` | Update warehouse pickup address only | `SELLER` |
| **Products** | `GET` | `/api/seller/products` | Paged products list of current seller | `SELLER` |
| | `POST` | `/api/seller/products` | Create product with image uploads & SKUs (`multipart/form-data`) | `SELLER` |
| | `PUT` | `/api/seller/products/{id}` | Update product, variants, and images | `SELLER` |
| | `DELETE` | `/api/seller/products/{id}` | Delete product | `SELLER` |
| **Orders** | `GET` | `/api/seller/orders` | List incoming customer orders assigned to seller | `SELLER` |
| | `PATCH` | `/api/seller/orders/{orderId}/status` | Update fulfillment status (`CONFIRMED`, `SHIPPED`, `DELIVERED`) | `SELLER` |
| | `PATCH` | `/api/seller/orders/{orderId}/cancel` | Cancel order with reason | `SELLER` |
| **Reports** | `GET` | `/api/seller/reports/dashboard` | Seller revenue, net earnings, order count dashboard | `SELLER` |
| | `GET` | `/api/seller/reports/transactions` | Paged seller wallet transaction history | `SELLER` |

### 4. Customer Portal (`/api/users`, `/api/user`, `/api/orders`)
*Requires `hasRole('USER')` or `isAuthenticated()`*

| Group | Method | Endpoint | Description |
|---|---|---|---|
| **Profile** | `GET` | `/api/users/me` | Current user profile information |
| | `PUT` | `/api/users/update-profile` | Update personal details (name, phone, gender) |
| | `PUT` | `/api/users/update-image` | Upload user avatar (`multipart/form-data`) |
| **Address** | `GET` | `/api/users/addresses` | List saved delivery addresses |
| | `POST` | `/api/users/addresses` | Add new delivery address |
| | `PUT` | `/api/users/addresses/{id}` | Update delivery address |
| | `DELETE` | `/api/users/addresses/{id}` | Delete delivery address |
| **Cart** | `GET` | `/api/user/cart` | Get current shopping cart (with discounts & breakdown) |
| | `POST` | `/api/user/cart/items` | Add product SKU to cart |
| | `PUT` | `/api/user/cart/items/{cartItemId}` | Update item quantity |
| | `DELETE` | `/api/user/cart/items/{cartItemId}` | Remove item from cart |
| | `POST` | `/api/user/cart/coupon` | Apply promotional coupon code |
| | `DELETE` | `/api/user/cart/coupon` | Remove applied coupon code |
| **Orders** | `POST` | `/api/orders/checkout` | Multi-vendor checkout (splits orders per seller automatically; supports optional `Idempotency-Key` header or `idempotencyKey` body field) |
| | `GET` | `/api/orders/user` | Order purchase history |
| **Wishlist** | `GET` | `/api/user/wishlist` | User's wishlist |
| | `POST` | `/api/user/wishlist/products/{id}` | Add product to wishlist |
| | `DELETE` | `/api/user/wishlist/products/{id}` | Remove product from wishlist |
| **Reviews** | `POST` | `/api/user/reviews` | Submit product review & rating (1-5 stars) |

### 5. Public APIs (`/api/public/...`)
*No authentication required*

| Method | Endpoint | Description |
|---|---|---|
| `GET` | `/api/public/home` | Single-call homepage aggregator (banners, categories, deals) |
| `GET` | `/api/public/products` | Browse & search products with keyword and category filter |
| `GET` | `/api/public/products/{id}` | Product detail with variants, images, and shop info |
| `GET` | `/api/public/categories` | Paged category list |
| `GET` | `/api/public/categories/tree` | Hierarchical category tree for public navigation |
| `GET` | `/api/public/categories/{id}` | Category detail |
| `GET` | `/api/public/reviews/product/{productId}` | Public product reviews and ratings |

### 6. AI Shopping Assistant (`/api/chat`)
| Method | Endpoint | Description | Access |
|---|---|---|---|
| `POST` | `/api/chat` | Send message to AI shopping assistant; returns advice text, `ProductCardDto`, `CategoryCardDto`, and `quickReplies` | Public / Hybrid (Guest -> Redis, User -> MySQL) |
| `GET` | `/api/chat/sessions` | List saved chat sessions of current user ordered by latest activity | Authenticated |
| `GET` | `/api/chat/sessions/{sessionId}/messages` | Get paged message history (`page`, `limit`) for a user-owned session | Authenticated |
| `POST` | `/api/chat/migrate` | Migrate guest conversation history from Redis (`guestSessionId`) into MySQL after login/register | Authenticated |
| `DELETE` | `/api/chat/sessions/{sessionId}` | Delete a user-owned chat session and its messages | Authenticated |

---

## ⚙️ Key Business Rules & Workflows

1. **Multi-Vendor Cart & Checkout Partitioning:**
   - Customers can add items from multiple distinct sellers into a single shopping cart.
   - During checkout (`/api/orders/checkout`), the system automatically splits the order into sub-orders grouped by seller, calculating platform fees and commissions independently.
2. **Checkout Concurrency Protection, Idempotency & Stock Sync:**
   - **Per-User Concurrency Lock:** Acquires a Redis distributed lock (`lock:checkout:user:{userId}`, 30s TTL, token-verified Lua release) and a MySQL `PESSIMISTIC_WRITE` row lock on `Cart` (`findByUserIdWithLock`) to block duplicate parallel checkouts (`409 Conflict`) and safely degrade to DB locking if Redis is unavailable.
   - **Timeout & Retry Idempotency:** Accepts an optional `Idempotency-Key` header (or `idempotencyKey` JSON field, max 100 chars). Completed results are cached in Redis (`idempotency:checkout:{userId}:{key}`, 24h TTL) and enforced in MySQL via `UNIQUE(user_id, idempotency_key)` (`uk_payment_order_user_idem`) so retried requests return the original `PaymentOrderResponseDto` without duplicate orders or double stock deduction.
   - **Atomic Stock Cache & Cancellation Sync:** `StockCacheService` uses atomic `SET NX` (`setIfAbsent`) for lazy stock initialization, and `CancelOrderCommandHandler` resyncs Redis stock (`syncStock`) via `TransactionSynchronization.afterCommit()` after DB inventory restoration.
3. **Inactive Seller Validation Barrier:**
   - Products belonging to sellers in `PENDING_VERIFICATION`, `SUSPENDED`, `BANNED`, `DEACTIVATED`, or `CLOSED` status are strictly blocked from being checked out.
   - If an inactive seller's product is in a user's cart, checkout throws a business validation exception with clear localized messaging.
4. **Category Commission Rates & Accounting:**
   - Every category can define a `commissionRate` (e.g. 8.5%).
   - When an order completes, the platform computes `platformFee = sellingPrice * (commissionRate / 100)` for accurate marketplace accounting.
5. **Seller KYC Lifecycle & Role Synchronization:**
   - Registration creates a seller with `PENDING_VERIFICATION` (user has role `CUSTOMER`).
   - Admin approves KYC (`ACTIVE`) -> User is automatically granted `ROLE_SELLER`.
   - If Admin suspends (`SUSPENDED`) or bans (`BANNED`) the seller -> `ROLE_SELLER` is automatically revoked, protecting the platform.
6. **AI Chatbot RAG, Real-Time Source-of-Truth & Dual Memory:**
   - **Least-Privilege Data Boundary:** Only active products (`Seller.status = ACTIVE` with SKU stock > 0) and categories are embedded into Chroma DB. Sensitive tables (`users`, `orders`, `transactions`, `bank_details`) are strictly excluded.
   - **Real-Time Backend Source-of-Truth:** Vector search filters independently across products and categories to retrieve candidate IDs; the backend always hydrates `ProductCardDto` directly from live MySQL records (`findAllByIdIn`) to ensure accurate real-time prices/stocks and drops any unavailable or suspended-seller items.
   - **Dual Chat Storage & Migration:** Guest chats persist in Redis (`chat:guest:{guestSessionId}`, 24h TTL, 6-message sliding window) and migrate seamlessly to MySQL (`chat_sessions`, `chat_messages`) via `POST /api/chat/migrate` when the customer logs in or registers.
   - **Prompt Injection Defense:** Externalized prompt templates (`src/main/resources/prompts/chatbot-system-prompt.st`) isolate retrieved context and user queries inside XML delimiters (`<system_instructions>`, `<rag_context>`).

---

## 🚀 Getting Started

### Prerequisites
- JDK 17+
- Docker & Docker Compose (for MySQL 8.4, Redis 7, Chroma DB 0.5.23)
- Maven 3.8+
- Ollama (local `nomic-embed-text` / `llama3:8b`) and/or a Google Gemini API Key

### Infrastructure Startup
Start MySQL (`3307`), Redis (`6379`), and Chroma DB (`8000`) via Docker Compose:
```bash
docker compose up -d
```

### Environment Configuration
Copy `.env.example` to `.env` and configure your credentials:

```env
SERVER_PORT=8080
DB_URL=jdbc:mysql://localhost:3307/ecommerce-db?createDatabaseIfNotExist=true
DB_USERNAME=root
DB_PASSWORD=your_mysql_password
security.jwt.secret=your_jwt_secret_at_least_32_bytes_long
security.jwt.reset-secret=your_reset_secret_at_least_32_bytes_long
REDIS_HOST=localhost
REDIS_PORT=6379
SPRING_MAIL_HOST=smtp.gmail.com
SPRING_MAIL_USERNAME=your-email@gmail.com
SPRING_MAIL_PASSWORD=your-google-app-password

# AI Providers (gemini | ollama)
AI_CHAT_PROVIDER=gemini
AI_EMBEDDING_PROVIDER=ollama
GEMINI_API_KEY=your_gemini_api_key
GEMINI_MODEL=gemini-2.5-flash
GEMINI_EMBED_MODEL=text-embedding-004
OLLAMA_BASE_URL=http://localhost:11434
OLLAMA_CHAT_MODEL=llama3:8b
OLLAMA_EMBED_MODEL=nomic-embed-text
CHROMA_HOST=http://localhost
CHROMA_PORT=8000
```

### Build & Run
```bash
# Run all unit tests
mvn test

# Run checkout concurrency & idempotency integration tests (requires Docker)
mvn test -Dtest=DuplicateCheckoutIntegrationTest

# Start the Spring Boot application
mvn spring-boot:run
```

---

## 🧪 Testing & Verification

- **Unit Tests:** Run `mvn test` (JUnit 5 & Mockito covering commands, queries, checkout locks, idempotency cache, AI RAG services, mappers, controllers, and business rules; `*IntegrationTest` classes are excluded by default).
- **Integration Tests:** Run `mvn test -Dtest=DuplicateCheckoutIntegrationTest` (requires Docker; tests real MySQL 8.0 Testcontainer row locks, parallel same-user checkout prevention, and `Idempotency-Key` retries; configured via [`src/test/resources/docker-java.properties`](src/test/resources/docker-java.properties)).
- **Postman Collection & Manual Failure Flows:** Ready-to-run collection at [`docs/postman/Ecommerce-Multivendor.postman_collection.json`](docs/postman/Ecommerce-Multivendor.postman_collection.json) including end-to-end flows (`admin/ai`, `chat`) and a dedicated `test/` folder for hands-on failure testing (race condition, stock limit, idempotency/timeout retry, server crash rollback, Redis outage fallback, SQL lock) documented in [`docs/postman/TEST_FLOW_GUIDE.md`](docs/postman/TEST_FLOW_GUIDE.md).
- **API Documentation:** Comprehensive Frontend specification in [`docs/api_endpoints.md`](docs/api_endpoints.md).
