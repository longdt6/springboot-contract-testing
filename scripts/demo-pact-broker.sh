#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
BROKER_URL="${PACT_BROKER_URL:-http://localhost:9292}"
DOCKER_BROKER_URL="http://host.docker.internal:9292"
VERSION="${DEMO_VERSION:-1.0.0}"

echo "============================================================"
echo " 1. Ensuring Pact JSON contracts are freshly generated..."
echo "============================================================"
"$ROOT_DIR/scripts/run-all-local.sh"

echo ""
echo "============================================================"
echo " 2. Checking Pact Broker availability at $BROKER_URL ..."
echo "============================================================"
if ! curl -sf "$BROKER_URL" >/dev/null; then
  echo "ERROR: Pact Broker is not running at $BROKER_URL"
  echo "Run: docker compose up -d"
  exit 1
fi

echo ""
echo "============================================================"
echo " 3. Publishing all Pact JSON files to Pact Broker..."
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
echo " 4. Verifying Spring Boot Providers against Pact Broker..."
echo "    (Results are published back to Pact Broker UI)"
echo "============================================================"
cd "$ROOT_DIR"
mvn test -Ppact-broker \
  -Dpactbroker.url="$BROKER_URL" \
  -Dpact.provider.version="$VERSION" \
  -Dpact.provider.branch="main"

echo ""
echo "============================================================"
echo " 5. Creating 'uat' environment & checking can-i-deploy..."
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
echo "Running can-i-deploy gate for inventory-service:$VERSION -> uat:"
docker run --rm pactfoundation/pact-cli:latest \
  broker can-i-deploy \
  --pacticipant="inventory-service" \
  --version="$VERSION" \
  --to-environment="uat" \
  --broker-base-url="$DOCKER_BROKER_URL"

echo ""
echo "============================================================"
echo " DONE! Open Pact Broker UI in browser: $BROKER_URL"
echo "============================================================"
