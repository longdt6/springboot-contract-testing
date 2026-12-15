# Spring Boot Polyglot Contract Testing Demo (Pact + Pact Broker)

Bản demo hoàn chỉnh về **Consumer-Driven Contract Testing (CDCT)** với **Pact & Pact Broker**, thiết kế cho hệ thống microservices đa ngôn ngữ chuẩn production:
- **Production-style `inventory-service` (Spring Boot 3.4.5, Java 21)**: kết nối **PostgreSQL** (Spring Data JPA + Flyway), **Redis Cache** (`RedisCacheManager` + `@Cacheable`), **External Pricing HTTP API** (`RestClient` + timeout), và **`GlobalExceptionHandler`** (`@RestControllerAdvice`) — nhưng **Pact Provider Test chỉ dùng `@WebMvcTest` + `Spring6MockMvcTestTarget` (~1 giây, không cần dựng DB/Redis/Testcontainers)**!
- **REST API (Spring Boot ↔ Spring Boot)**: `order-service` (`RestClient`) gọi `inventory-service` (cả `200 OK` và `404 Not Found`).
- **Event-Driven Messaging (Spring Kafka)**: `order-service` (`KafkaTemplate`) phát `OrderCreatedEvent` sang `notification-service` (`@KafkaListener`) — **chạy test hoàn toàn không cần Kafka broker**.
- **Polyglot Consumer chạy thật (Angular / TypeScript + Kong Header)**: `angular-consumer` dùng `@pact-foundation/pact` + Jest gửi header `X-Consumer-Id` (mô phỏng Kong Gateway), publish Pact JSON lên Pact Broker và được Spring Boot `inventory-service` tự động verify.
- **Pact Broker Web UI & CI/CD Gate**: Chạy trực tiếp với **Pact Broker OSS** (`http://localhost:9292`) trên Docker, hiển thị Network Graph, Verification Matrix xanh/đỏ theo thời gian thực và chặn deploy bằng `can-i-deploy`.

> **Tài liệu kiến trúc & vận hành:**
> - Kiến trúc Non-Prod/Enterprise (OSS vs PactFlow, 1 Pact Broker đa môi trường, Kong Gateway, Expand-Contract, `@WebMvcTest` vs Component Testing): [docs/pact-broker-deployment-guide.md](docs/pact-broker-deployment-guide.md).
> - Luồng tích hợp CI/CD tổng thể cho mọi service (sơ đồ Consumer / Provider / Hybrid + lệnh `publish`, `verify`, `can-i-deploy`, `record-deployment` / `record-release`, Webhook): [docs/cicd-pact-broker-guide.md](docs/cicd-pact-broker-guide.md).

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

    subgraph Broker["Pact Broker OSS (Docker :9292)"]
        PactBroker[("Pact Broker + PostgreSQL<br/>Network Graph / Matrix / can-i-deploy")]
    end

    Angular -. "1. Publish Pact JSON<br/>(displayName, currency)" .-> PactBroker
    Order -. "1. Publish HTTP Pact JSON<br/>(sku, availableQuantity)" .-> PactBroker
    Notif -. "1. Publish Message Pact JSON<br/>(OrderCreatedEvent)" .-> PactBroker

    PactBroker -. "2. Verify & publish result<br/>(Java + Angular!)" .-> Inventory
    PactBroker -. "2. Verify & publish result<br/>(Kafka Event!)" .-> Order

    Order == "GET /api/inventory/{sku}" ==> Inventory
    Order == "Kafka topic: order.created" ==> Notif
    Angular == "GET /api/inventory/{sku} (via Kong)" ==> Inventory
```

### Yêu cầu môi trường
- **Docker** (Docker Desktop / OrbStack / Colima) — để chạy Pact Broker OSS + PostgreSQL
- **Java 21** & **Maven 3.9+**
- **Node.js 20+** & **npm** (cho `angular-consumer`)

---

## Phần 1: Khởi Động Pact Broker & Chạy Luồng Xanh (Green Flow)

```bash
# 1. Bật Pact Broker UI (http://localhost:9292) + PostgreSQL
docker compose up -d

# 2. Chạy trọn luồng: Consumer tests -> Publish lên Pact Broker -> Provider verify -> record-deployment -> can-i-deploy
./scripts/run-demo.sh
```

Mở trình duyệt tại **`http://localhost:9292`** để xem:
- **Network Graph**: sơ đồ quan hệ `angular-web → inventory-service`, `order-service → inventory-service`, `notification-service → order-service`.
- **Verification Matrix**: toàn bộ ô đều chuyển **XANH** (`1.0.0` deployed trên `uat`).
- **Kết quả `can-i-deploy`**: `Computer says yes`.

> Kết nối PostgreSQL của Pact Broker từ máy ngoài (DBeaver/TablePlus/psql nếu cần xem bảng): `localhost:5433`, DB `pactbroker`, user `pactbroker`, password `pactbroker_password`.

---

## Phần 2: 3 Kịch Bản Demo Breaking Change (Cập Nhật Đỏ Trực Tiếp Trên Pact Broker UI!)

Sau khi chạy Phần 1 (các contract đã nằm trên Pact Broker), bạn có thể chạy từng kịch bản phá vỡ hợp đồng dưới đây. Mỗi lần chạy, kết quả FAIL sẽ **tự động publish lên Pact Broker UI**!

### Kịch bản 1 — Phá vỡ REST API Contract (Spring ↔ Spring)
> **Tình huống:** Dev của `inventory-service` refactor đổi tên field `availableQuantity` thành `stockCount`.

1. Mở `inventory-service/src/main/java/com/demo/inventory/model/InventoryItem.java` và thêm `@com.fasterxml.jackson.annotation.JsonProperty("stockCount")` lên `availableQuantity`:
   ```java
   @com.fasterxml.jackson.annotation.JsonProperty("stockCount")
   int availableQuantity,
   ```
2. Chạy verify riêng `inventory-service` (với version mới `1.1.0` để thấy rõ trên Matrix):
   ```bash
   mvn -pl inventory-service clean test -Dpact.provider.version=1.1.0
   ```
3. **Kết quả:**
   - Build **FAIL ngay trong ~1 giây** (không cần bật `order-service`, Postgres hay Redis!).
   - `angular-web`: **PASSED** (không dùng `availableQuantity`).
   - `order-service`: **FAILED** — `Actual map is missing the following keys: availableQuantity`.
   - Mở `http://localhost:9292` → thấy Matrix của `inventory-service:1.1.0` báo **ĐỎ** với `order-service`, và chạy `can-i-deploy --pacticipant inventory-service --version 1.1.0 --to-environment uat` sẽ **CHẶN DEPLOY (`Computer says no`)**!
4. Xóa annotation để khôi phục.

---

### Kịch bản 2 — Phá vỡ Messaging / Kafka Contract (Không cần bật Kafka!)
> **Tình huống:** Dev của `order-service` đổi tên field `customerEmail` trong `OrderCreatedEvent` thành `buyerEmail`.

1. Mở `order-service/src/main/java/com/demo/order/event/OrderCreatedEvent.java` và thêm annotation lên `customerEmail`:
   ```java
   @com.fasterxml.jackson.annotation.JsonProperty("buyerEmail")
   String customerEmail,
   ```
2. Chạy verify riêng `order-service`:
   ```bash
   mvn -pl order-service -Dtest=OrderEventProviderPactTest clean test -Dpact.provider.version=1.1.0
   ```
3. **Kết quả:** `OrderEventProviderPactTest` **FAIL trong ~2 giây** — báo rõ `notification-service` đang cần field `customerEmail` trên Kafka event `an order created event`, đồng thời cập nhật trạng thái **ĐỎ** trên Pact Broker UI!
4. Xóa annotation để khôi phục.

---

### Kịch bản 3 — Phá vỡ Contract của Hệ Thống Ngoài Java (Polyglot: Angular / Mobile)
> **Tình huống:** Dev Java thấy `order-service` **không dùng** field `displayName` của `inventory-service`, tưởng field thừa nên đổi tên thành `productName`.

1. Mở `inventory-service/src/main/java/com/demo/inventory/model/InventoryItem.java` và thêm annotation lên `displayName`:
   ```java
   @com.fasterxml.jackson.annotation.JsonProperty("productName")
   String displayName,
   ```
2. Chạy verify riêng Spring Boot `inventory-service`:
   ```bash
   mvn -pl inventory-service clean test -Dpact.provider.version=1.2.0
   ```
3. **Kết quả:**
   - Contract của `order-service` (Java): **PASSED**!
   - Contract của `angular-web` (TypeScript/Angular qua Kong): **FAILED ngay lập tức** — `Actual map is missing the following keys: displayName`!
   - Trên Pact Broker UI (`http://localhost:9292`), `order-service` vẫn **XANH** nhưng `angular-web` chuyển **ĐỎ** → chứng minh pipeline Java bảo vệ trực tiếp được team Frontend Angular / Mobile mà không cần build app Frontend/Mobile!
4. Xóa annotation và chạy lại `./scripts/run-demo.sh` để khôi phục trạng thái xanh sạch.

---

## Dọn Dẹp Sau Khi Demo

```bash
docker compose down -v
```
