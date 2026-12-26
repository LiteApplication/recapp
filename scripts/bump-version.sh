#!/usr/bin/env bash
# Bumps versionCode (+1) and versionName in app/build.gradle.kts, commits that and tags the commit vX.Y.Z.
# Pushing the tag to GitHub publishes the version to Google Play (.github/workflows/release.yml).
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
# The commit holds only the bump, and nothing is touched if it cannot be tagged
git -C "$root" diff --quiet HEAD -- app/build.gradle.kts || { echo "app/build.gradle.kts has uncommitted changes" >&2; exit 1; }
! git -C "$root" rev-parse -q --verify "refs/tags/v$new" >/dev/null || { echo "Tag v$new already exists" >&2; exit 1; }
sed -i -e "s/^\( *versionCode = \)[0-9]*/\1$((code + 1))/" -e "s/^\( *versionName = \)\".*\"/\1\"$new\"/" "$f"
git -C "$root" commit -q -m "bump version" -- app/build.gradle.kts
git -C "$root" tag -a "v$new" -m "v$new"
echo "versionName $name -> $new, versionCode $code -> $((code + 1)), tagged v$new"
echo "Publish with: git push --atomic github HEAD v$new"
