#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
# Points git at .githooks/ (commit-msg checks `type(scope): what`). Run once per clone.
set -euo pipefail
cd "$(dirname "$0")/.."
git config core.hooksPath .githooks
echo "Git hooks installed (.githooks/)."
