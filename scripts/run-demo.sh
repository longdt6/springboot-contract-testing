#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BROKER_URL="${PACT_BROKER_URL:-http://localhost:9292}"
DOCKER_BROKER_URL="${PACT_BROKER_DOCKER_URL:-http://host.docker.internal:9292}"
VERSION="${DEMO_VERSION:-1.0.0}"

echo "============================================================"
echo " 0. Checking Pact Broker at $BROKER_URL ..."
echo "============================================================"
if ! curl -sf "$BROKER_URL" >/dev/null; then
  echo "ERROR: Pact Broker is not running at $BROKER_URL"
  echo "Start it first with: docker compose up -d"
  exit 1
fi

echo ""
echo "============================================================"
echo " 1. Running Consumer Pact Tests (generating Pact JSONs)"
echo "    - angular-consumer     (TypeScript / Pact JS + Kong header)"
echo "    - notification-service (Spring Kafka Message Consumer)"
echo "    - order-service        (Spring HTTP Consumer)"
echo "============================================================"
rm -f "$ROOT_DIR/pacts/"*.json

cd "$ROOT_DIR/angular-consumer"
if [ ! -d "node_modules" ]; then
  npm install
fi
npm test

cd "$ROOT_DIR"
mvn -pl notification-service test
mvn -pl order-service -Dtest=InventoryConsumerPactTest test

echo ""
echo "============================================================"
echo " 2. Publishing all Pact JSON contracts to Pact Broker..."
echo "============================================================"
docker run --rm \
  -v "$ROOT_DIR/pacts:/pacts:ro" \
  pactfoundation/pact-cli:latest \
  publish /pacts \
  --consumer-app-version="$VERSION" \
  --branch="main" \
  --broker-base-url="$DOCKER_BROKER_URL"

echo ""
echo "============================================================"
echo " 3. Running Provider Verification against Pact Broker..."
echo "    - order-service     (Kafka Message Provider -> verifies notification-service)"
echo "    - inventory-service (@WebMvcTest HTTP Provider -> verifies order-service & angular-web)"
echo "    (Verification results are published back to Pact Broker UI)"
echo "============================================================"
mvn -pl order-service -Dtest=OrderEventProviderPactTest test \
  -Dpactbroker.url="$BROKER_URL" \
  -Dpact.provider.version="$VERSION" \
  -Dpact.provider.branch="main"

mvn -pl inventory-service -Dtest=InventoryProviderPactTest test \
  -Dpactbroker.url="$BROKER_URL" \
  -Dpact.provider.version="$VERSION" \
  -Dpact.provider.branch="main"

echo ""
echo "============================================================"
echo " 4. Recording deployments to 'uat' & checking can-i-deploy"
echo "============================================================"
docker run --rm pactfoundation/pact-cli:latest \
  broker create-environment --name="uat" --no-production \
  --broker-base-url="$DOCKER_BROKER_URL" || true

for service in angular-web order-service notification-service inventory-service; do
  docker run --rm pactfoundation/pact-cli:latest \
    broker record-deployment \
    --pacticipant="$service" \
    --version="$VERSION" \
    --environment="uat" \
    --broker-base-url="$DOCKER_BROKER_URL"
done

echo ""
echo "Checking can-i-deploy for inventory-service:$VERSION -> uat:"
docker run --rm pactfoundation/pact-cli:latest \
  broker can-i-deploy \
  --pacticipant="inventory-service" \
  --version="$VERSION" \
  --to-environment="uat" \
  --broker-base-url="$DOCKER_BROKER_URL"

echo ""
echo "============================================================"
echo " ALL PASSED! Open Pact Broker UI: $BROKER_URL"
echo "============================================================"
