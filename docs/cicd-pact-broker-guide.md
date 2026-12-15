# CI/CD Integration Guide with Pact Broker (Applicable to All Services)

This document standardizes the **CI/CD ↔ Pact Broker** integration workflow across **all services** in a microservices architecture — regardless of tech stack (Java/Spring Boot, Angular/TypeScript, Mobile iOS/Android, Go, .NET, etc.) or protocol (REST API, Kafka/Event Messaging).

---

## 1. End-to-End CI/CD Flow (All Services)

```mermaid
flowchart TD
    Trigger["Push code / Merge PR"] --> CIStart

    subgraph CI["CI Stage (Build & Test)"]
        CIStart["Identify Service Role"]
        Step1A["1A. If Consumer<br/>Run Consumer Pact Test &amp; Publish .json"]
        Step1B["1B. If Provider<br/>Pull Pacts, Verify &amp; Push PASS/FAIL"]
        BuildImg["Build Artifact / Docker Image<br/>(tag = GIT_SHA)"]
        FailCI["Fail CI / Block Merge"]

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
        Deploy["Deploy (K8s / Helm / CDN)<br/>or Release Mobile App"]
        Step3["3. Post-deploy<br/>record-deployment (Web/BE)<br/>or record-release (Mobile)"]
        BlockCD["Block Deployment"]

        Step2 -- "YES (exit 0)" --> Deploy
        Step2 -- "NO (exit 1)" --> BlockCD
        Deploy --> Step3
    end

    Step2 -- "2. Query Matrix for env" --> Broker
    Step3 -- "3. Record live version<br/>in dev / uat / prod" --> Broker

    Broker -. "4. (Optional) Webhook when<br/>Consumer updates contract" .-> Step1B
```

---

## 2. Service Roles & Applicable Steps

Every service in the system falls into one of three archetypes (with examples from this repository):

| Service Archetype | Examples in This System | Step 1A: Consumer Publish | Step 1B: Provider Verify | Step 2: `can-i-deploy` | Step 3: Post-deploy |
|---|---|:---:|:---:|:---:|:---:|
| **Pure Consumer** | `angular-web`, `notification-service`, Mobile App | **Yes** | No | **Yes** | `record-deployment` *(Web/BE)* or `record-release` *(Mobile)* |
| **Pure Provider** | `inventory-service` | No | **Yes** | **Yes** | `record-deployment` |
| **Hybrid (Both)** | `order-service` *(calls `inventory-service` via REST & publishes Kafka events to `notification-service`)* | **Yes** | **Yes** | **Yes** | `record-deployment` |

> **Key takeaway:** Whether a service is a Consumer, Provider, or Hybrid, the **CD Stage (Steps 2 & 3) is 100% identical** — only `--pacticipant="$SERVICE_NAME"` changes.

---

## 3. Step-by-Step Guide (With Repository Examples)

### Step 1A: CI — Consumer Test & Publish Contract *(Consumers & Hybrid Services)*

Run Consumer Pact Tests (against a local Mock Server or Message Pact — no live provider required) to generate contract `.json` files, then publish them to the Pact Broker tagged with `$GIT_SHA` and `$GIT_BRANCH`.

**Example — Spring Boot Consumer** (`order-service` or `notification-service`):
```bash
# 1. Run Consumer Pact Test to generate JSON files in target/pacts/
mvn -pl order-service test -Dtest=InventoryConsumerPactTest

# 2. Publish Pact JSON files to Pact Broker
pact-broker publish order-service/target/pacts \
  --consumer-app-version="$GIT_SHA" \
  --branch="$GIT_BRANCH" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

**Example — Frontend / Non-Java Consumer** (`angular-web`):
```bash
# 1. Run Jest + Pact JS to generate the JSON contract
(cd angular-consumer && npm test)

# 2. Publish to Pact Broker
pact-broker publish pacts/angular-web-inventory-service.json \
  --consumer-app-version="$GIT_SHA" \
  --branch="$GIT_BRANCH" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

*(If the CI runner does not have `pact-broker` preinstalled, run it via Docker `docker run --rm -v "$PWD/pacts:/pacts:ro" pactfoundation/pact-cli:latest publish ...` or `npx -y -p @pact-foundation/pact-cli pact-broker publish ...`.)*

---

### Step 1B: CI — Provider Pull Contracts, Verify & Publish Results *(Providers & Hybrid Services)*

Run Provider Verification Tests: pull all relevant consumer contracts from the Broker, replay them against the real provider code, and publish the `PASS`/`FAIL` verification results back to the Broker.

**Example — Spring Boot HTTP Provider** ([InventoryProviderPactTest.java](../inventory-service/src/test/java/com/demo/inventory/contract/InventoryProviderPactTest.java)):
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

**Example — Spring Boot Kafka Event Provider** ([OrderEventProviderPactTest.java](../order-service/src/test/java/com/demo/order/contract/OrderEventProviderPactTest.java)):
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

> **PR / Feature branch note:**
> - To validate a PR locally or in CI without recording verification history in the Broker, set `-Dpact.verifier.publishResults=false`.
> - On `main` (or release branches), `publishResults=true` **must** be enabled so Step 2 (`can-i-deploy`) has verification data in the Matrix.

---

### Step 2: CD (Pre-deploy) — `can-i-deploy` Safety Gate *(All Services)*

Run **immediately before** deploying (`helm upgrade`, `kubectl apply`, CDN deploy, or Mobile App release) to the target environment (`dev`, `uat`, `prod`):

```bash
pact-broker can-i-deploy \
  --pacticipant="$SERVICE_NAME" \
  --version="$GIT_SHA" \
  --to-environment="$TARGET_ENV" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

*Example:* `--pacticipant="inventory-service"` (or `"order-service"`, `"angular-web"`) with `--to-environment="uat"`.

**What happens:**
- The Broker evaluates the **Verification Matrix** for `$TARGET_ENV`:
  - If `$SERVICE_NAME` is a **Provider**: has `$GIT_SHA` verified **PASS** against every consumer version currently live in `$TARGET_ENV`?
  - If `$SERVICE_NAME` is a **Consumer**: has the contract for `$GIT_SHA` been verified **PASS** by the provider version currently live in `$TARGET_ENV`?
  - If `$SERVICE_NAME` is **Hybrid**: checks **both directions** simultaneously.
- **`Computer says yes` (`exit 0`)** → proceed with deployment.
- **`Computer says no` (`exit 1`)** → halt the CD pipeline and block the incompatible deployment.

---

### Step 3: CD (Post-deploy) — Record Live Version *(All Services)*

Run **immediately after** a successful deployment or release to the target environment. Choose the command that matches the service's deployment model:

#### 3a. Backend Microservices & Web Apps (`record-deployment`)
Only **one active version** runs in each environment at a time (deploying a new version automatically replaces the previous one):

```bash
pact-broker record-deployment \
  --pacticipant="$SERVICE_NAME" \
  --version="$GIT_SHA" \
  --environment="$TARGET_ENV" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

#### 3b. Mobile Apps / Public SDKs (`record-release` & `record-support-ended`)
Multiple versions (`1.2.0`, `1.3.0`, `1.4.0`, etc.) remain active concurrently on user devices:

```bash
# When releasing a new Mobile App version to the store (keeps older supported versions active)
pact-broker record-release \
  --pacticipant="mobile-app" \
  --version="1.4.0" \
  --environment="prod" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"

# When enforcing a Force Update (retire version 1.2.0 so backends no longer need to verify it)
pact-broker record-support-ended \
  --pacticipant="mobile-app" \
  --version="1.2.0" \
  --environment="prod" \
  --broker-base-url="$PACT_BROKER_URL" \
  --broker-username="$PACT_RW_USER" \
  --broker-password="$PACT_RW_PASS"
```

---

### Step 4 (Optional Advanced): Webhook-Triggered Provider Verification

When a Consumer (`angular-web`, `order-service`, Mobile, etc.) updates and publishes a contract, the Provider may have no new commits to trigger Step 1B automatically. To shorten feedback loops:
- Configure a **Webhook** in the Pact Broker for the `contract_requiring_verification_published` event.
- The Broker calls the GitLab CI / GitHub Actions / Jenkins API to trigger **only the Step 1B verification job** on the target Provider repository (verifying the specific `$PACT_URL` passed by the webhook in ~10–20 seconds — **without** building a Docker image or deploying).
- Results appear immediately in the Matrix so the Consumer's `can-i-deploy` check can proceed.

---

## 4. Versioning, Environment Variables & CI/CD Security Conventions

| Variable | Source | Convention & Security |
|---|---|---|
| `SERVICE_NAME` | Repo / Pipeline config | Consistent `pacticipant` name shared across test code and Pact Broker (e.g., `inventory-service`, `order-service`, `angular-web`) |
| `GIT_SHA` | CI built-in (`$CI_COMMIT_SHA` / `$GITHUB_SHA`) | Unique `--version` matching the Docker image tag 1-to-1 (Mobile apps may use SemVer + build number, e.g., `1.4.0+120`) |
| `GIT_BRANCH` | CI built-in (`$CI_COMMIT_REF_NAME` / `$GITHUB_REF_NAME`) | Associates contracts and verification results with their Git branch |
| `TARGET_ENV` | CD stage (`dev`, `uat`, `prod`) | Standard environment names registered once in the Pact Broker across the entire system |
| `PACT_BROKER_URL` | CI Variable | Internal HTTPS URL of the Pact Broker (hosted in a Private VPC / VPN with `ALLOW_PUBLIC_READ=false`) |
| `PACT_RW_USER` / `PACT_RW_PASS` | CI Secret (masked) | **Read-Write** credentials scoped strictly to CI/CD pipelines; local developers should use **Read-Only** credentials only |
