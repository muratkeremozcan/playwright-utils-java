#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

echo "Running library and backend tests..."
./gradlew :playwright-utils:test :backend:test "$@"
