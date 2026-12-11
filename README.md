# Spring Boot Polyglot Contract Testing Demo (Pact)

Bản demo hoàn chỉnh về **Consumer-Driven Contract Testing (CDCT)** với **Pact**, thiết kế cho hệ thống microservices đa ngôn ngữ chuẩn production:
- **Production-style `inventory-service` (Spring Boot 3.4.5, Java 21)**: kết nối **PostgreSQL** (Spring Data JPA + Flyway), **Redis Cache** (`RedisCacheManager` + `@Cacheable`), **External Pricing HTTP API** (`RestClient` + timeout), và **`GlobalExceptionHandler`** (`@RestControllerAdvice`) — nhưng **Pact Provider Test chỉ cần `@WebMvcTest` + `Spring6MockMvcTestTarget` (~1 giây, 0 Docker/Testcontainers)**!
- **REST API (Spring Boot ↔ Spring Boot)**: `order-service` (`RestClient`) gọi `inventory-service` (cả 200 OK và 404 Not Found).
- **Event-Driven Messaging (Spring Kafka)**: `order-service` (`KafkaTemplate`) phát `OrderCreatedEvent` sang `notification-service` (`@KafkaListener`) — **chạy test hoàn toàn không cần Kafka broker**.
- **Polyglot Consumer chạy thật (Angular / TypeScript + Kong Header)**: `angular-consumer` dùng `@pact-foundation/pact` + Jest gửi header `X-Consumer-Id` (mô phỏng Kong Gateway), sinh Pact JSON chuẩn mở và được Spring Boot `inventory-service` tự động verify.
- **2 chế độ chạy**: mặc định chạy local siêu nhanh qua thư mục `pacts/` (không cần Docker), kèm sẵn `docker-compose.yml` cho **Pact Broker UI** & `can-i-deploy`.

> **Tài liệu kiến trúc & vận hành Non-Prod/Enterprise** (so sánh Pact Broker OSS vs PactFlow, mô hình 1 Pact Broker đa môi trường, Kong Gateway patterns, Expand-Contract pattern): xem [docs/pact-broker-deployment-guide.md](docs/pact-broker-deployment-guide.md).

---

## Kiến Trúc Demo

```mermaid
flowchart LR
    subgraph Polyglot["Non-Java Consumer (Node / TypeScript)"]
        Angular["angular-consumer<br/>(Pact JS + Jest)<br/>Header: X-Consumer-Id (Kong)"]
    end

    subgraph Spring["Spring Boot 3.4.5 Microservices (Java 21 + Maven)"]
        Order["order-service<br/>HTTP Consumer + Kafka Producer"]
        Inventory["inventory-service<br/>HTTP Provider<br/>(Postgres + Redis + Pricing API)<br/>Verify bằng @WebMvcTest (~1s)"]
        Notif["notification-service<br/>Kafka Consumer (@KafkaListener)"]
    end

    subgraph Contracts["Contract Store"]
        Pacts[("pacts/*.json<br/>(hoặc Pact Broker UI)")]
    end

    Angular -. "npm test<br/>(dùng displayName, currency)" .-> Pacts
    Order -. "mvn test<br/>(dùng sku, availableQuantity)" .-> Pacts
    Notif -. "mvn test<br/>(OrderCreatedEvent)" .-> Pacts

    Pacts -. "Verify cả Java & Angular!" .-> Inventory
    Pacts -. "Verify Kafka Event!" .-> Order

    Order == "GET /api/inventory/{sku}" ==> Inventory
    Order == "Kafka topic: order.created" ==> Notif
    Angular == "GET /api/inventory/{sku} (via Kong)" ==> Inventory
```

### Yêu cầu môi trường
- **Java 21** & **Maven 3.9+**
- **Node.js 20+** & **npm** (cho `angular-consumer`)
- **Docker** (chỉ cần khi demo phần mở rộng Pact Broker UI)

---

## Phần 1: Chạy Toàn Bộ Luồng Xanh (Green Flow)

Chạy 1 lệnh duy nhất để sinh toàn bộ Pact JSON (từ Angular/TS, `notification-service`, `order-service`) và chạy Provider Verification trên Spring Boot:

```bash
./scripts/run-all-local.sh
```

Hoặc chạy tay từng bước khi thuyết trình để người xem thấy rõ từng giai đoạn:

```bash
# 1. Consumer ngoài Java (Angular/TypeScript) sinh Pact JSON
cd angular-consumer
npm install
npm test
# -> Sinh ra: pacts/angular-web-inventory-service.json

# 2. Quay lại root, chạy toàn bộ 3 Spring Boot modules
cd ..
mvn test
# Thứ tự Maven tự động chạy:
#   (a) notification-service -> sinh pacts/notification-service-order-service.json
#   (b) order-service        -> sinh pacts/order-service-inventory-service.json
#                            -> verify notification-service-order-service.json (không cần Kafka!)
#   (c) inventory-service    -> verify CẢ order-service (200 & 404) LẪN angular-web (Kong header)!
```

Sau khi chạy xong, mở thử 3 file trong thư mục `pacts/` để minh họa **Pact JSON là chuẩn mở độc lập ngôn ngữ**:
- `pacts/angular-web-inventory-service.json` (do TypeScript/Pact JS sinh ra)
- `pacts/order-service-inventory-service.json` (do Java/Pact JVM sinh ra)
- `pacts/notification-service-order-service.json` (contract cho Kafka event)

---

## Phần 2: 3 Kịch Bản Demo Breaking Change (Điểm Ăn Tiền)

### Kịch bản 1 — Phá vỡ REST API Contract (Spring ↔ Spring)
> **Tình huống:** Dev của `inventory-service` refactor đổi tên field `availableQuantity` thành `stockCount`.

1. Mở `inventory-service/src/main/java/com/demo/inventory/model/InventoryItem.java` và đổi `availableQuantity` thành `stockCount`:
   ```java
   public record InventoryItem(
           String sku,
           String displayName,
           int stockCount, // <-- Đổi từ availableQuantity -> stockCount
           BigDecimal unitPrice,
           String currency
   ) {}
   ```
2. Chỉ chạy test riêng của `inventory-service` (không cần bật `order-service` hay database):
   ```bash
   mvn -pl inventory-service clean test
   ```
3. **Kết quả:** Build **FAIL ngay lập tức**! Output chỉ rõ:
   - Contract của `angular-web`: **PASSED** (vì Angular không dùng `availableQuantity`).
   - Contract của `order-service`: **FAILED** — `Expected availableQuantity=42 (Integer) but was missing`.
4. Hoàn tác lại về `availableQuantity`.

---

### Kịch bản 2 — Phá vỡ Messaging / Kafka Contract (Không cần bật Kafka!)
> **Tình huống:** Dev của `order-service` đổi tên field `customerEmail` trong `OrderCreatedEvent` thành `buyerEmail` (hoặc xóa đi).

1. Mở `order-service/src/main/java/com/demo/order/event/OrderCreatedEvent.java` và đổi `customerEmail` thành `buyerEmail` (cập nhật lời gọi nếu cần, hoặc đổi tên JSON property bằng `@JsonProperty("buyerEmail")`).
   Cách nhanh nhất khi live demo — thêm annotation trên `customerEmail`:
   ```java
   @com.fasterxml.jackson.annotation.JsonProperty("buyerEmail")
   String customerEmail,
   ```
2. Chạy test riêng của `order-service`:
   ```bash
   mvn -pl order-service clean test
   ```
3. **Kết quả:** `OrderEventProviderPactTest` **FAIL trong vài giây** — báo rõ `notification-service` đang mong đợi field `customerEmail` trong Kafka event `an order created event`.
4. Xóa `@JsonProperty("buyerEmail")` để khôi phục.

---

### Kịch bản 3 — Phá vỡ Contract của Hệ Thống Ngoài Java (Polyglot: Angular / Mobile)
> **Tình huống:** Dev Java kiểm tra trong repo backend thấy `order-service` **không hề dùng** field `displayName` của `inventory-service`, tưởng là field thừa nên xóa (hoặc đổi thành `productName`).

1. Mở `inventory-service/src/main/java/com/demo/inventory/model/InventoryItem.java` và thêm `@com.fasterxml.jackson.annotation.JsonProperty("productName")` lên `displayName` (hoặc đổi tên field):
   ```java
   @com.fasterxml.jackson.annotation.JsonProperty("productName")
   String displayName,
   ```
2. Chạy test riêng của Spring Boot `inventory-service`:
   ```bash
   mvn -pl inventory-service clean test
   ```
3. **Kết quả:**
   - Contract của `order-service` (Java): **PASSED**!
   - Contract của `angular-web` (TypeScript/Angular): **FAILED ngay lập tức** — `Expected displayName="Mechanical Keyboard Pro" (String) but was missing`!
   - **Thông điệp chốt hạ:** Pipeline Java/Spring Boot tự động bảo vệ được Frontend Angular, Mobile App (iOS/Android) và các consumer ngoài Java mà **không cần build hay chạy app Frontend/Mobile** trong CI của backend!
4. Xóa annotation để khôi phục về trạng thái xanh sạch.

---

## Phần 3 (Bonus): Demo Pact Broker UI & `can-i-deploy` bằng Docker

Nếu muốn trình diễn giao diện **Pact Broker Web UI** (biểu đồ Network Graph giữa các service, bảng Verification Matrix và lệnh chặn deploy `can-i-deploy`):

```bash
# 1. Khởi động Pact Broker + PostgreSQL (chỉ mất vài giây)
docker compose up -d

# 2. Publish toàn bộ pacts, chạy verify từ Broker, ghi nhận deployment lên 'uat' và test can-i-deploy
./scripts/demo-pact-broker.sh

# 3. Mở trình duyệt xem Web UI:
#    http://localhost:9292
```

Khi demo xong, dọn dẹp container bằng:
```bash
docker compose down -v
```
