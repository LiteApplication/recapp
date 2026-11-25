#!/usr/bin/env bash
# Bumps versionCode (+1) and versionName in app/build.gradle.kts.
# Usage: scripts/bump-version.sh <major|minor|patch|X.Y.Z>
set -euo pipefail
arg="${1:?usage: bump-version.sh <major|minor|patch|X.Y.Z>}"
root="$(cd "$(dirname "$0")/.." && pwd)"
f="$root/app/build.gradle.kts"
code=$(sed -n 's/^ *versionCode = \([0-9]*\).*/\1/p' "$f")
name=$(sed -n 's/^ *versionName = "\(.*\)".*/\1/p' "$f")
[ -n "$code" ] && [ -n "$name" ] || { echo "versionCode/versionName not found in $f" >&2; exit 1; }
IFS=. read -r maj min pat <<< "$name"
case "$arg" in
  major) new="$((maj + 1)).0.0" ;;
  minor) new="$maj.$((min + 1)).0" ;;
  patch) new="$maj.$min.$((pat + 1))" ;;
  *) [[ "$arg" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]] || { echo "Invalid version: $arg" >&2; exit 1; }; new="$arg" ;;
esac
sed -i -e "s/^\( *versionCode = \)[0-9]*/\1$((code + 1))/" -e "s/^\( *versionName = \)\".*\"/\1\"$new\"/" "$f"
echo "versionName $name -> $new, versionCode $code -> $((code + 1))"
