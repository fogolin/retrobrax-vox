#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Checks commit subjects / PR titles against `type(scope): what`
# (docs/operations/TESTING.md "Commit subjects"). Same types as the Bits repos.
#
#   scripts/check-subjects.sh "feat(nlu): parse radio stations"   one subject
#   git log --format=%s main.. | scripts/check-subjects.sh        one per line
#   scripts/check-subjects.sh --file .git/COMMIT_EDITMSG          commit-msg hook
set -uo pipefail

TYPES='feat|fix|perf|refactor|docs|test|ci|build|chore|style|ops|security|revert'
MAX_LENGTH=100
PATTERN="^(${TYPES})(\([a-z0-9][a-z0-9,./_-]*\))?!?: [^ ]"

check() {
  local s="$1"
  # Git's own merge and revert subjects pass, like the Bits hook.
  [[ "$s" =~ ^(Merge|Revert\ \") ]] && return 0
  if [[ ! "$s" =~ $PATTERN ]]; then
    echo "✗ \"$s\": not \"type(scope): what\", type one of ${TYPES//|/, }" >&2
    return 1
  fi
  if (( ${#s} > MAX_LENGTH )); then
    echo "✗ \"$s\": longer than $MAX_LENGTH characters" >&2
    return 1
  fi
  return 0
}

status=0
if [[ "${1:-}" == "--file" ]]; then
  subject=$(grep -v '^#' "${2:?--file needs a path}" | sed -n '/[^[:space:]]/{p;q}')
  check "$subject" || status=1
elif [[ $# -gt 0 ]]; then
  for s in "$@"; do check "$s" || status=1; done
else
  while IFS= read -r s; do
    [[ -z "$s" ]] && continue
    check "$s" || status=1
  done
fi
exit $status
