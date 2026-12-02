#!/usr/bin/env bash
set -euo pipefail

# Extract the release notes body for a given SemVer version from CHANGELOG.md.
# Usage: ./scripts/extract-release-notes.sh 4.0.0

if [[ $# -ne 1 ]]; then
  echo "Usage: $0 <version>" >&2
  exit 1
fi

VERSION="${1#v}"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
CHANGELOG="$ROOT_DIR/CHANGELOG.md"

if [[ ! -f "$CHANGELOG" ]]; then
  echo "Error: CHANGELOG.md not found at $CHANGELOG" >&2
  exit 1
fi

NOTES="$(awk -v ver="$VERSION" '
  BEGIN { found = 0 }
  /^## \[/ {
    if (found) { exit }
    if (index($0, "## [" ver "]") == 1) {
      found = 1
      next
    }
  }
  found { print }
' "$CHANGELOG")"

if [[ -z "${NOTES//[[:space:]]/}" ]]; then
  echo "Error: No changelog entry found for version $VERSION in $CHANGELOG" >&2
  exit 1
fi

printf '%s\n' "$NOTES"
