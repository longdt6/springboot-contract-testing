# Hướng Dẫn Kiến Trúc & Triển Khai Pact Broker (Non-Prod / Enterprise)

Tài liệu này tổng hợp các câu hỏi kiến trúc & vận hành phổ biến nhất khi đưa **Consumer-Driven Contract Testing (Pact)** vào hệ thống microservices thực tế (Spring Boot, Angular, Mobile, Kong API Gateway).

---

## 1. So Sánh Pact Broker Open Source (OSS) vs PactFlow (Commercial)

Pact Broker Open Source (`pactfoundation/pact-broker`) là **miễn phí 100% theo giấy phép MIT License**, dùng thoải mái cho non-prod, CI/CD và doanh nghiệp thương mại.

| Tiêu chí | Pact Broker OSS (`pactfoundation/pact-broker`) | PactFlow (Bản thương mại — SmartBear) |
|---|---|---|
| **License & Chi phí** | **Miễn phí 100% (MIT License)** | Trả phí theo gói (Managed SaaS hoặc On-Prem Enterprise) |
| **Polyglot (Spring, Angular, Mobile iOS/Android, Go, .NET...)** | **Đầy đủ** | Đầy đủ |
| **Lưu Pact JSON & Web UI (Network Graph, Matrix)** | **Đầy đủ** | Đầy đủ + giao diện quản trị nâng cao |
| **CI/CD Gate (`can-i-deploy`, `record-deployment`)** | **Đầy đủ** | Đầy đủ |
| **Webhooks (trigger Provider CI khi Consumer đổi contract)** | **Đầy đủ** | Đầy đủ + quản lý Secrets riêng biệt |
| **Bi-Directional Contract Testing (OpenAPI / Swagger)** | Không có | **Có** (so sánh Pact của Consumer với OpenAPI spec của Provider/Gateway) |
| **Bảo mật & Phân quyền** | Basic Auth (tách tài khoản Read-Write và Read-Only) | SSO / SAML / OAuth / RBAC chi tiết theo team & Audit Logs |
| **Vận hành** | Tự host (rất nhẹ: 1 container Broker + PostgreSQL) | Managed SaaS hoặc Self-hosted Enterprise |

> **Khuyến nghị thực tế:** Hầu hết các tổ chức nên bắt đầu bằng **Pact Broker OSS** vì đã có trọn vẹn 100% tính năng cốt lõi (`publish`, `verify`, `webhooks`, `can-i-deploy`, `record-deployment`, Network Diagram). Chỉ cần cân nhắc nâng cấp lên PactFlow khi doanh nghiệp thực sự yêu cầu **SSO/RBAC phân quyền sâu** hoặc **Bi-Directional Contract Testing với OpenAPI**.

---

## 2. Kiến Trúc Triển Khai: CHỈ DÙNG 1 PACT BROKER CHO MỌI MÔI TRƯỜNG

Một hiểu nhầm phổ biến là dựng mỗi môi trường (`dev`, `sit`, `uat`, `prod`) một Pact Broker riêng. **Không nên làm vậy!**

Đúng chuẩn kiến trúc là **chỉ dựng DUY NHẤT 1 Pact Broker instance** trong cụm hạ tầng CI/CD (non-prod/tooling cluster). Trong Broker đó, bạn khai báo các môi trường (`dev`, `uat`, `prod`) và gọi `record-deployment` mỗi lần deploy.

```mermaid
flowchart TB
    subgraph Tooling["CI/CD & Tooling Cluster (Nội bộ / Non-Prod)"]
        CI["CI/CD Pipelines<br/>(GitLab CI / GitHub Actions / Jenkins)"]
        Broker["Single Pact Broker (OSS)<br/>1 instance duy nhất"]
        PG[("PostgreSQL<br/>Lưu Pact JSON & Verification Matrix")]
        Broker --- PG
    end

    subgraph Envs["Runtime Environments (Tách biệt khỏi Pact Broker)"]
        DEV["DEV Environment"]
        UAT["UAT / Staging"]
        PROD["PRODUCTION"]
    end

    CI -- "1. Publish Pact & Verify" --> Broker
    Broker -. "2. Webhook trigger Provider CI" .-> CI
    CI -- "3. can-i-deploy --to uat/prod" --> Broker
    CI -- "4. Deploy nếu PASS" --> DEV
    CI -- "4. Deploy nếu PASS" --> UAT
    CI -- "4. Deploy nếu PASS" --> PROD
    CI -- "5. record-deployment (dev/uat/prod)" --> Broker
```

### Tại sao thiết kế này hiệu quả?
1. **Đối chiếu chính xác theo môi trường:** Khi `inventory-service v2.1.0` chuẩn bị deploy lên `uat`, lệnh `can-i-deploy --to-environment uat` hỏi Pact Broker: *"v2.1.0 đã được verify PASS với đúng phiên bản của `order-service` và `angular-web` hiện đang chạy trên `uat` chưa?"*
2. **Không nằm trên luồng traffic production:** Pact Broker chỉ phục vụ CI/CD và developer. Nếu Pact Broker bảo trì hay restart, toàn bộ microservices trên Production vẫn hoạt động 100% bình thường.
3. **Hạ tầng cực nhẹ:**
   - Container `pactfoundation/pact-broker`: ~256–512MB RAM, stateless, có sẵn Helm Chart cho Kubernetes.
   - Database **PostgreSQL**: chỉ lưu JSON contract và metadata verification nên dung lượng rất nhỏ (có thể dùng chung Postgres nội bộ có sẵn).

### Checklist vận hành tối thiểu khi đưa lên Non-Prod / Enterprise
- [ ] **HTTPS / TLS:** Đặt Pact Broker phía sau Ingress/Nginx có chứng chỉ TLS nội bộ.
- [ ] **Phân tách tài khoản Basic Auth:**
  - `PACT_BROKER_BASIC_AUTH_USERNAME` / `PASSWORD`: cấp **Read-Write** chỉ cho CI/CD pipelines.
  - `PACT_BROKER_BASIC_AUTH_READ_ONLY_USERNAME` / `PASSWORD`: cấp **Read-Only** cho developer xem UI và chạy verify local.
- [ ] **Mở outbound network cho Webhooks:** Cho phép Pact Broker gọi HTTP tới CI server (GitLab/GitHub/Jenkins) để tự động chạy verification job phía Provider khi có contract mới.
- [ ] **Backup & Data Retention:** Backup định kỳ PostgreSQL; nếu CI build hàng trăm lần/ngày, đặt cronjob dọn dẹp các pact version cũ không còn gắn với môi trường nào.

---

## 3. Tích Hợp API Gateway (Kong) Vào Contract Testing

Tùy vào vai trò của Kong trong hệ thống, có 2 pattern áp dụng:

### Pattern A: Kong làm Routing / Auth / Header Injection (Phổ biến nhất — đang dùng trong Demo này)
- Kong không sửa đổi JSON body, mà chỉ định tuyến (`/api/inventory/{sku}`) và inject header nhận diện client như `X-Consumer-Id`, `X-Consumer-Username` sau khi xác thực JWT/API Key.
- **Cách áp dụng:**
  - Consumer (`angular-web`, Mobile iOS/Android) viết Pact test mô tả đúng request đi tới backend, bao gồm header mà Kong inject (trong demo: `X-Consumer-Id: angular-web`).
  - Backend Provider (`inventory-service`) verify trực tiếp contract này ở tầng Spring Boot test.
  - Cấu hình routing/plugin của Kong được kiểm thử riêng bằng Kong declarative config test (`deck validate` / smoke test).

### Pattern B: Kong có biến đổi Request/Response (Request/Response Transformer Plugin) hoặc làm Façade
- Nếu Kong thực sự sửa đổi cấu trúc JSON body hoặc gộp response, bạn có 2 lựa chọn:
  1. Chạy Pact Provider Verification trỏ `HttpTestTarget` trực tiếp qua **Kong instance chạy trong CI** (đặt trước backend Provider).
  2. Dùng **Bi-Directional Contract Testing** (so sánh Pact Consumer với OpenAPI Spec mà Kong quản lý).

---

## 4. Chiến Lược Thay Đổi Contract An Toàn Trên Production (Expand-Contract Pattern)

Khi Provider **bắt buộc** phải đổi tên hoặc thay đổi cấu trúc một field đang được sử dụng (VD: đổi `availableQuantity` -> `stockCount`), không bao giờ được sửa đùng một cái trong 1 lần deploy (Pact Broker sẽ lập tức báo đỏ và chặn `can-i-deploy`!).

Thay vào đó, áp dụng **Expand-Contract Pattern (3 bước zero-downtime)**:

1. **Bước 1 — Expand (Mở rộng tương thích ngược):**
   - `inventory-service` trả về **đồng thời cả 2 field**: `availableQuantity` (cũ) **và** `stockCount` (mới).
   - Chạy Pact verify -> **PASS 100%** (Tolerant Reader bỏ qua field thừa `stockCount`) -> Deploy `inventory-service` an toàn.
2. **Bước 2 — Migrate Consumers:**
   - Cập nhật lần lượt các Consumer (`order-service`, `mobile-app`, `angular-web`) chuyển sang đọc `stockCount`, cập nhật Pact test và deploy lên `prod`.
   - Với Mobile App (user nâng cấp chậm), Pact Broker theo dõi chính xác **tất cả version Mobile đang active** cho đến khi không còn version nào đòi `availableQuantity`.
3. **Bước 3 — Contract (Thu gọn):**
   - Khi trên Pact Broker không còn Consumer đang chạy nào phụ thuộc vào `availableQuantity`, `inventory-service` xóa field cũ -> chạy Pact verify **PASS** -> Deploy sạch sẽ!

---

## 5. Q&A Thực Tế Khi Áp Dụng Vào Spring Boot Microservices

### 5.1. Tại sao Spring `@RestController` KHÔNG push API doc (Swagger/OpenAPI) lên Pact Broker OSS?

Đây là khác biệt cốt lõi giữa **Consumer-Driven Contract Testing (Pact OSS)** và **Bi-Directional Contract Testing (PactFlow)**:

| Khía cạnh | Consumer-Driven (Pact OSS — dùng trong Demo) | Bi-Directional (PactFlow — bản trả phí) |
|---|---|---|
| **Ai push Contract?** | **Consumer** (`order-service`, `angular-web`, Mobile) sinh Pact JSON và push lên Broker | Cả 2 bên: Consumer push Pact JSON; Provider push **OpenAPI/Swagger (`openapi.json`)** sinh từ `springdoc-openapi` |
| **Spring Provider gửi gì lên Broker?** | **Kết quả verify (`PASS`/`FAIL`)** sau khi chạy test gọi thật vào `InventoryController` | File `openapi.json` + kết quả functional test nội bộ |
| **Độ tin cậy** | **Rất cao** — kiểm chứng trực tiếp code thật của Controller, DTO, ExceptionHandler | Phụ thuộc việc OpenAPI spec có khớp 100% với implementation hay không |

---

### 5.2. Service thật có PostgreSQL, Redis, External HTTP API — Pact Provider Test có phải dựng full Spring Context & Testcontainers không?

**KHÔNG cần!** (Và theo best practice là **không nên** dựng DB/Redis/External HTTP cho Contract Test.)

Trong bản demo này, `inventory-service` có đầy đủ **PostgreSQL (JPA + Flyway)**, **Redis Cache (`RedisCacheManager`)**, và **External Pricing HTTP API (`RestClient`)** giống production, nhưng `AbstractInventoryProviderPactTest` chỉ dùng **`@WebMvcTest(controllers = InventoryController.class)` + `Spring6MockMvcTestTarget` + `@MockitoBean InventoryService`**:

| Loại Test | Cách dựng trong Spring Boot | Mục tiêu kiểm chứng | Tốc độ & Hạ tầng |
|---|---|---|---|
| **Component Testing** *(VD: `springboot-compoent-testing-demo`)* | `@SpringBootTest(RANDOM_PORT)` + **Testcontainers** (PostgreSQL + Redis) + **WireMock** | Kiểm chứng **wiring nội bộ** của 1 service (SQL/Flyway, Redis cache hit/evict, HTTP timeout/retry) | Chậm hơn, cần Docker |
| **Contract Testing (Pact Provider)** *(repo này)* | **`@WebMvcTest`** + **`Spring6MockMvcTestTarget`** + **`@MockitoBean`** theo `@State` | Kiểm chứng **bề mặt API Contract** (URL, HTTP method, Kong headers, status code, JSON schema, `@RestControllerAdvice`) với mọi Consumer | **~1 giây, 0 Docker / 0 Testcontainers** |

> **Mẹo cấu hình Spring Boot để `@WebMvcTest` không kéo theo Redis/DB:** Luôn đặt `@EnableCaching` và `@EnableConfigurationProperties` trên các `@Configuration` class riêng (như `RedisCacheConfig`, `RestClientConfig`) thay vì gắn trực tiếp lên `@SpringBootApplication`. Khi đó `@WebMvcTest(InventoryController.class)` chỉ nạp đúng tầng Web MVC + `GlobalExceptionHandler` mà không đòi hỏi `DataSource` hay `RedisConnectionFactory`.
