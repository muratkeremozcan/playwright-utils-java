#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "${BASH_SOURCE[0]}")/.."

if ! git rev-parse --git-dir >/dev/null 2>&1; then
	echo "Error: run this script inside the Git repository." >&2
	exit 1
fi

git config core.hooksPath .githooks
chmod +x .githooks/pre-commit

echo "Git hooks configured. Each commit now runs 'make fix' and 'make precommit'."
echo "To skip them in an emergency: git commit --no-verify"
