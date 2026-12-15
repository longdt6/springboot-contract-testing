# Hướng Dẫn Tích Hợp CI/CD Với Pact Broker (Áp Dụng Cho Mọi Service)

Tài liệu này chuẩn hoá quy trình tích hợp **CI/CD ↔ Pact Broker** áp dụng chung cho **toàn bộ service** trong hệ thống microservices — bất kể ngôn ngữ (Java/Spring Boot, Angular/TypeScript, Mobile iOS/Android, Go, .NET...) hay giao thức (REST API, Kafka/Event Messaging).

---

## 1. Sơ Đồ Luồng CI/CD Tổng Thể (Cho Mọi Service)
```mermaid
flowchart TD
    Trigger["Push code / Merge PR"] --> CIStart

    subgraph CI["CI Stage (Build & Test)"]
        CIStart["Xác định vai trò Service"]
        Step1A["1A. Nếu là Consumer<br/>Chạy Consumer Pact Test &amp; Publish .json"]
        Step1B["1B. Nếu là Provider<br/>Pull Pacts, Verify &amp; Push PASS/FAIL"]
        BuildImg["Build Artifact / Docker Image<br/>(tag = GIT_SHA)"]
        FailCI["Dừng CI / Chặn Merge"]

        CIStart --> Step1A
        CIStart --> Step1B
        Step1A -- "PASS" --> BuildImg
        Step1B -- "PASS" --> BuildImg
        Step1A -- "FAIL" --> FailCI
        Step1B -- "FAIL" --> FailCI
    end

    Broker[("Pact Broker<br/>(Contracts + Verification Matrix)")]

    Step1A -- "1A. Publish Pact JSON<br/>(version = GIT_SHA)" --> Broker
    Broker -- "1B. Pull consumer pacts" --> Step1B
    Step1B -- "1B. Push PASS / FAIL<br/>(version = GIT_SHA)" --> Broker

    BuildImg --> Step2

    subgraph CD["CD Stage (Deploy dev / uat / prod)"]
        Step2{"2. Pre-deploy Gate<br/>can-i-deploy --to-environment env"}
        Deploy["Deploy (K8s / Helm / CDN)<br/>hoặc Release Mobile App"]
        Step3["3. Post-deploy<br/>record-deployment (Web/BE)<br/>hoặc record-release (Mobile)"]
        BlockCD["Chặn Deploy"]

        Step2 -- "YES (exit 0)" --> Deploy
        Step2 -- "NO (exit 1)" --> BlockCD
        Deploy --> Step3
    end

    Step2 -- "2. Hỏi Matrix cho env" --> Broker
    Step3 -- "3. Cập nhật version đang chạy<br/>trên dev / uat / prod" --> Broker

    Broker -. "4. (Tuỳ chọn) Webhook khi<br/>Consumer đổi contract" .-> Step1B
```

---

## 2. Phân Loại Vai Trò Service & Các Bước Áp Dụng

Mọi service trong hệ thống đều rơi vào 1 trong 3 nhóm sau (xem ví dụ trực tiếp trong repo này):

| Nhóm Service | Ví dụ trong hệ thống | Bước 1A: Consumer Publish | Bước 1B: Provider Verify | Bước 2: `can-i-deploy` | Bước 3: Post-deploy |
|---|---|:---:|:---:|:---:|:---:|
| **Consumer thuần** | `angular-web`, `notification-service`, Mobile App | **Có** | Không | **Có** | `record-deployment` *(Web/BE)* hoặc `record-release` *(Mobile)* |
| **Provider thuần** | `inventory-service` | Không | **Có** | **Có** | `record-deployment` |
| **Hybrid (Cả 2)** | `order-service` *(gọi REST `inventory-service` & phát Kafka event cho `notification-service`)* | **Có** | **Có** | **Có** | `record-deployment` |

> **Điểm chung quan trọng:** Dù là Consumer, Provider hay Hybrid, **CD Stage (Bước 2 & Bước 3) giống hệt nhau 100%** — chỉ thay tên `--pacticipant="$SERVICE_NAME"`.

---

## 3. Chi Tiết Từng Bước (Kèm Ví Dụ Thực Tế)

### Bước 1A: CI — Consumer Test & Publish Contract *(dành cho Consumer / Hybrid)*

Chạy Consumer Pact Test (dùng Mock Server / Message Pact, không cần dựng service thật) để sinh file contract `.json`, sau đó đẩy lên Pact Broker gắn với `$GIT_SHA` và `$GIT_BRANCH`.

**Ví dụ — Spring Boot Consumer** (`order-service` hoặc `notification-service`):
```bash
# 1. Chạy Consumer Pact Test sinh file JSON vào target/pacts/
mvn -pl order-service test -Dtest=InventoryConsumerPactTest

# 2. Publish file Pact JSON lên Pact Broker
pact-broker publish order-service/target/pacts \
  --consumer-app-version="$GIT_SHA" \
  --branch="$GIT_BRANCH" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

**Ví dụ — Frontend / Non-Java Consumer** (`angular-web`):
```bash
# 1. Chạy Jest + Pact JS sinh file JSON
(cd angular-consumer && npm test)

# 2. Publish lên Pact Broker
pact-broker publish pacts/angular-web-inventory-service.json \
  --consumer-app-version="$GIT_SHA" \
  --branch="$GIT_BRANCH" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

*(Nếu CI runner không cài sẵn `pact-broker`, có thể chạy qua Docker `docker run --rm -v "$PWD/pacts:/pacts:ro" pactfoundation/pact-cli:latest publish ...` hoặc `npx -y -p @pact-foundation/pact-cli pact-broker publish ...`.)*

---

### Bước 1B: CI — Provider Pull Contract, Verify & Publish Kết Quả *(dành cho Provider / Hybrid)*

Chạy Provider Verification Test: kéo toàn bộ contract của các consumer đang phụ thuộc vào service này từ Broker, chạy verify vào code thật của Provider, rồi đẩy kết quả `PASS`/`FAIL` ngược lại Broker.

**Ví dụ — Spring Boot HTTP Provider** ([InventoryProviderPactTest.java](../inventory-service/src/test/java/com/demo/inventory/contract/InventoryProviderPactTest.java)):
```bash
mvn -pl inventory-service test \
  -Dtest=InventoryProviderPactTest \
  -Dpactbroker.url="$PACT_BROKER_URL" \
  -Dpactbroker.auth.username="$PACT_RW_USER" \
  -Dpactbroker.auth.password="$PACT_RW_PASS" \
  -Dpact.provider.version="$GIT_SHA" \
  -Dpact.provider.branch="$GIT_BRANCH" \
  -Dpact.verifier.publishResults=true
```

**Ví dụ — Spring Boot Kafka Event Provider** ([OrderEventProviderPactTest.java](../order-service/src/test/java/com/demo/order/contract/OrderEventProviderPactTest.java)):
```bash
mvn -pl order-service test \
  -Dtest=OrderEventProviderPactTest \
  -Dpactbroker.url="$PACT_BROKER_URL" \
  -Dpactbroker.auth.username="$PACT_RW_USER" \
  -Dpactbroker.auth.password="$PACT_RW_PASS" \
  -Dpact.provider.version="$GIT_SHA" \
  -Dpact.provider.branch="$GIT_BRANCH" \
  -Dpact.verifier.publishResults=true
```

> **Lưu ý trên PR / Feature branch:**
> - Nếu chỉ muốn kiểm thử thử nghiệm trên PR mà chưa muốn ghi lịch sử lên Broker, đặt `-Dpact.verifier.publishResults=false`.
> - Khi merge vào `main` (hoặc release branch), **bắt buộc** bật `publishResults=true` để Bước 2 (`can-i-deploy`) có dữ liệu đối chiếu trên Matrix.

---

### Bước 2: CD (Pre-deploy) — Cổng Kiểm Tra `can-i-deploy` *(Mọi Service)*

Chạy **ngay trước** bước deploy (`helm upgrade`, `kubectl apply`, deploy CDN, hoặc submit Mobile App) lên môi trường đích (`dev`, `uat`, `prod`):

```bash
pact-broker can-i-deploy \
  --pacticipant="$SERVICE_NAME" \
  --version="$GIT_SHA" \
  --to-environment="$TARGET_ENV" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

*Ví dụ cụ thể:* `--pacticipant="inventory-service"` (hoặc `"order-service"`, `"angular-web"`) và `--to-environment="uat"`.

**Điều gì diễn ra:**
- Broker kiểm tra **Verification Matrix** trên `$TARGET_ENV`:
  - Nếu `$SERVICE_NAME` là **Provider**: version `$GIT_SHA` đã verify **PASS** với tất cả consumer đang sống trên `$TARGET_ENV` chưa?
  - Nếu `$SERVICE_NAME` là **Consumer**: contract của version `$GIT_SHA` đã được Provider đang sống trên `$TARGET_ENV` verify **PASS** chưa?
  - Nếu `$SERVICE_NAME` là **Hybrid**: kiểm tra đồng thời **cả 2 chiều**!
- **`Computer says yes` (`exit 0`)** → cho phép tiếp tục deploy.
- **`Computer says no` (`exit 1`)** → dừng pipeline CD, chặn deploy lỗi tương thích.

---

### Bước 3: CD (Post-deploy) — Ghi Nhận Phiên Bản Đang Chạy *(Mọi Service)*

Chạy **ngay sau khi** deploy / release thành công lên môi trường đích. Có 2 lệnh tuỳ theo đặc thù triển khai của service:

#### 3a. Backend Microservices & Web App (`record-deployment`)
Mỗi môi trường chỉ có **1 phiên bản duy nhất** đang chạy (deploy bản mới sẽ tự động thay thế bản cũ):

```bash
pact-broker record-deployment \
  --pacticipant="$SERVICE_NAME" \
  --version="$GIT_SHA" \
  --environment="$TARGET_ENV" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

#### 3b. Mobile App / Public SDK (`record-release` & `record-support-ended`)
Nhiều phiên bản (`1.2.0`, `1.3.0`, `1.4.0`...) cùng sống song song trên máy người dùng:

```bash
# Khi phát hành bản Mobile mới lên store (giữ nguyên các bản cũ đang supported)
pact-broker record-release \
  --pacticipant="mobile-app" \
  --version="1.4.0" \
  --environment="prod" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"

# Khi thực hiện Force Update (ngừng hỗ trợ bản cũ 1.2.0) để Backend không phải verify nữa
pact-broker record-support-ended \
  --pacticipant="mobile-app" \
  --version="1.2.0" \
  --environment="prod" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

---

### Bước 4 (Tuỳ chọn nâng cao): Webhook Trigger Provider Verification

Khi bất kỳ Consumer nào (`angular-web`, `order-service`, Mobile...) thay đổi contract và publish lên Broker, Provider có thể chưa có commit mới để CI tự chạy lại Bước 1B. Để rút ngắn thời gian phản hồi:
- Cấu hình **Webhook** trên Pact Broker cho sự kiện `contract_requiring_verification_published`.
- Broker tự động gọi API của GitLab CI / GitHub Actions / Jenkins kích hoạt **riêng job Bước 1B** của Provider tương ứng (chỉ chạy verify với `$PACT_URL` từ Webhook, mất ~10–20 giây, **không** build Docker image và **không** deploy).
- Ngay sau đó kết quả xuất hiện trên Matrix để Consumer chạy `can-i-deploy` thành công.

---

## 4. Quy Ước Version, Biến Môi Trường & Bảo Mật CI/CD

| Biến | Nguồn | Quy ước & Bảo mật |
|---|---|---|
| `SERVICE_NAME` | Repo / Pipeline config | Tên `pacticipant` thống nhất giữa code test & Pact Broker (VD: `inventory-service`, `order-service`, `angular-web`) |
| `GIT_SHA` | CI built-in (`$CI_COMMIT_SHA` / `$GITHUB_SHA`) | Dùng làm `--version` khớp 1-1 với Docker image tag (Mobile có thể dùng SemVer + build number như `1.4.0+120`) |
| `GIT_BRANCH` | CI built-in (`$CI_COMMIT_REF_NAME` / `$GITHUB_REF_NAME`) | Gắn nhánh Git cho contract và kết quả verification |
| `TARGET_ENV` | CD stage (`dev`, `uat`, `prod`) | Khai báo thống nhất 1 lần trong Pact Broker cho toàn hệ thống |
| `PACT_BROKER_URL` | CI Variable | URL HTTPS nội bộ của Pact Broker (đặt trong Private VPC / VPN, tắt `ALLOW_PUBLIC_READ`) |
| `PACT_RW_USER` / `PACT_RW_PASS` | CI Secret (masked) | Tài khoản **Read-Write** chỉ cấp cho CI/CD; dev local chỉ dùng tài khoản **Read-Only** |
