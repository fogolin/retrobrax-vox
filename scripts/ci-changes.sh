#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Reads changed file paths (one per line) and prints `code=true` when any of
# them can affect the app or CI, `code=false` for docs only. ci.yml uses it to
# skip the build on docs-only pull requests (docs/operations/TESTING.md "CI").
#
#   gh api .../pulls/N/files --jq '.[].filename' | scripts/ci-changes.sh [--explain]
#   scripts/ci-changes.sh --all          # code=true
set -euo pipefail

if [[ "${1:-}" == "--all" ]]; then
  echo "code=true"
  exit 0
fi
explain=0
[[ "${1:-}" == "--explain" ]] && explain=1

code=false
while IFS= read -r f; do
  [[ -z "$f" ]] && continue
  case "$f" in
    docs/*|*.md|LICENSE|.github/pull_request_template.md) kind=docs ;;
    *) kind=code; code=true ;;
  esac
  [[ "$explain" == 1 ]] && echo "$kind  $f" >&2
done
echo "code=$code"
