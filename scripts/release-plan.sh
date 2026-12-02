#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Is there a release to make? (docs/operations/RELEASE.md). Yes only when:
#   - this is main;
#   - versionName in version.properties isn't 0.0.0;
#   - no tag v<versionName> exists yet;
#   - with --before <sha> (a push): the push changed versionName.
#
#   scripts/release-plan.sh [--before <sha>] [--github] [--branch <name>]
#
# Prints a summary, or with --github the `release=`, `version=`, `tag=` lines
# for $GITHUB_OUTPUT.
set -euo pipefail

before=""
github=0
branch="${GITHUB_REF_NAME:-$(git rev-parse --abbrev-ref HEAD)}"
while [[ $# -gt 0 ]]; do
  case "$1" in
    --before) before="$2"; shift 2 ;;
    --github) github=1; shift ;;
    --branch) branch="$2"; shift 2 ;;
    *) echo "unknown option: $1" >&2; exit 2 ;;
  esac
done

version_of() { sed -n 's/^versionName=\([^[:space:]]*\).*/\1/p' | head -1; }

version=$(version_of < version.properties)
if [[ ! "$version" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
  echo "error: versionName '$version' in version.properties is not MAJOR.MINOR.PATCH" >&2
  exit 1
fi
tag="v$version"

reason=""
if [[ "$branch" != "main" ]]; then
  reason="not main ($branch)"
elif [[ "$version" == "0.0.0" ]]; then
  reason="0.0.0 is never released"
elif git rev-parse -q --verify "refs/tags/$tag" >/dev/null; then
  reason="$tag already exists"
elif [[ -n "$before" && ! "$before" =~ ^0+$ ]]; then
  previous=$(git show "$before:version.properties" 2>/dev/null | version_of || true)
  [[ "$previous" == "$version" ]] && reason="this push didn't change versionName ($version)"
fi

release=true
[[ -n "$reason" ]] && release=false

if [[ "$github" == 1 ]]; then
  echo "release=$release"
  echo "version=$version"
  echo "tag=$tag"
elif [[ "$release" == true ]]; then
  echo "Release $tag."
else
  echo "No release: $reason."
fi
