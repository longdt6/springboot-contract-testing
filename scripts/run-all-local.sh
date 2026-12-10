#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"

echo "============================================================"
echo " STEP 1: Polyglot Consumer (Angular/TypeScript + Pact JS)"
echo "============================================================"
cd "$ROOT_DIR/angular-consumer"
if [ ! -d "node_modules" ]; then
  npm install
fi
npm test

echo ""
echo "============================================================"
echo " STEP 2: Spring Boot Microservices (REST + Spring Kafka)"
echo "   1. notification-service -> generates Kafka Message Pact"
echo "   2. order-service        -> generates HTTP Pact & verifies Kafka Pact"
echo "   3. inventory-service    -> verifies BOTH order-service & angular-web!"
echo "============================================================"
cd "$ROOT_DIR"
mvn test

echo ""
echo "============================================================"
echo " ALL CONTRACT TESTS PASSED! Generated Pact JSON files:"
echo "============================================================"
ls -lh "$ROOT_DIR/pacts/"*.json
