#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Every CI step, in order, on your machine (docs/operations/TESTING.md).
# Run it on the last commit before marking a pull request ready.
#
#   scripts/ci-local.sh          skips the build when only docs changed vs origin/main
#   ALL=1 scripts/ci-local.sh    runs everything
#
# A step added or renamed here also goes into .github/workflows/verify.yml.
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
cd "$root"
base=$(git merge-base HEAD origin/main 2>/dev/null || git rev-list --max-parents=0 HEAD | tail -1)

step() { printf '\n\033[1m▶ %s\033[0m\n' "$1"; }

step "Commit subjects since $(git rev-parse --short "$base")"
git log --no-merges --format=%s "$base..HEAD" | scripts/check-subjects.sh

step "Secrets (gitleaks, whole history)"
if command -v gitleaks >/dev/null; then
  gitleaks git --no-banner --redact .
else
  echo "gitleaks not installed: skipped here, CI runs it (https://github.com/gitleaks/gitleaks#installing)"
fi

step "Script tests"
scripts/test-scripts.sh

if [[ "${ALL:-0}" != 1 ]]; then
  code=$( { git diff --name-only "$base"; git ls-files --others --exclude-standard; } | scripts/ci-changes.sh)
  if [[ "$code" == "code=false" ]]; then
    echo; echo "Docs only: build skipped (ALL=1 to run it)."
    exit 0
  fi
fi

step "Lint, unit tests, coverage floors, debug build"
./gradlew --no-daemon lintDebug lintRelease testDebugUnitTest koverVerifyDebug assembleDebug

echo; echo "ci-local: all green."
