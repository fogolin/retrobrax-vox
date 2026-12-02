#!/usr/bin/env bash
# SPDX-License-Identifier: GPL-3.0-or-later
#
# Downloads the Vosk models listed in scripts/models.txt into
# app/src/main/assets/models/<id>/, checking each zip's sha256 and each wake
# word against the model's vocabulary. Zips are cached in .cache/models/.
#
#   scripts/fetch-models.sh            every language
#   scripts/fetch-models.sh pt-BR      one language
set -euo pipefail

root=$(cd "$(dirname "$0")/.." && pwd)
cache="$root/.cache/models"
assets="$root/app/src/main/assets/models"
only="${1:-}"
mkdir -p "$cache" "$assets"

found=0
while read -r id model sha256 wake; do
  [[ -z "$id" || "$id" == \#* ]] && continue
  [[ -n "$only" && "$id" != "$only" ]] && continue
  found=1
  zip="$cache/$model.zip"
  if [[ ! -f "$zip" ]] || ! echo "$sha256  $zip" | sha256sum -c --status -; then
    echo "Downloading $model ($id)"
    curl -sSfL --retry 3 -o "$zip.part" "https://alphacephei.com/vosk/models/$model.zip"
    if ! echo "$sha256  $zip.part" | sha256sum -c --status -; then
      echo "error: $model.zip doesn't match the sha256 in scripts/models.txt" >&2
      rm -f "$zip.part"
      exit 1
    fi
    mv "$zip.part" "$zip"
  fi

  tmp=$(mktemp -d)
  trap 'rm -rf "$tmp"' EXIT
  unzip -q "$zip" -d "$tmp"
  src="$tmp/$model"
  [[ -d "$src" ]] || { echo "error: $model.zip has no $model/ folder" >&2; exit 1; }

  echo "Checking wake words for $id"
  python3 -I "$root/scripts/check-vocab.py" "$src" ${wake//,/ }

  rm -rf "${assets:?}/$id"
  mv "$src" "$assets/$id"
  # ModelStore re-unpacks on the device when this changes.
  echo "$model-${sha256:0:12}" > "$assets/$id/uuid"
  rm -rf "$tmp"
  trap - EXIT
  echo "OK $id → app/src/main/assets/models/$id ($(du -sh "$assets/$id" | cut -f1))"
done < "$root/scripts/models.txt"

if [[ "$found" == 0 ]]; then
  echo "error: no model for '${only}' in scripts/models.txt" >&2
  exit 1
fi
