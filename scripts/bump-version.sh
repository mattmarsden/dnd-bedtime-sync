#!/usr/bin/env bash
set -euo pipefail

# Bump app version in version.properties and stamp CHANGELOG.md.
# Usage: ./scripts/bump-version.sh <major|minor|patch|X.Y.Z>

if [[ $# -ne 1 ]]; then
  echo "Usage: $0 <major|minor|patch|X.Y.Z>" >&2
  exit 1
fi

ARG="$1"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION_FILE="$ROOT_DIR/version.properties"
CHANGELOG="$ROOT_DIR/CHANGELOG.md"

CURRENT_NAME="$(grep '^VERSION_NAME=' "$VERSION_FILE" | cut -d= -f2 | tr -d '[:space:]')"
CURRENT_CODE="$(grep '^VERSION_CODE=' "$VERSION_FILE" | cut -d= -f2 | tr -d '[:space:]')"

IFS='.' read -r MAJOR MINOR PATCH <<< "$CURRENT_NAME"
PATCH="${PATCH:-0}"

case "$ARG" in
  major)
    NEW_NAME="$((MAJOR + 1)).0.0"
    ;;
  minor)
    NEW_NAME="${MAJOR}.$((MINOR + 1)).0"
    ;;
  patch)
    NEW_NAME="${MAJOR}.${MINOR}.$((PATCH + 1))"
    ;;
  *)
    CLEAN="${ARG#v}"
    if [[ ! "$CLEAN" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
      echo "Error: Version must be major, minor, patch, or SemVer X.Y.Z (got: $ARG)" >&2
      exit 1
    fi
    NEW_NAME="$CLEAN"
    ;;
esac

NEW_CODE="$((CURRENT_CODE + 1))"
TODAY="$(date +%Y-%m-%d)"

cat > "$VERSION_FILE" <<EOF
VERSION_NAME=${NEW_NAME}
VERSION_CODE=${NEW_CODE}
EOF

if [[ -f "$CHANGELOG" ]] && grep -q '^## \[Unreleased\]' "$CHANGELOG"; then
  TMP_FILE="$(mktemp)"
  awk -v ver="$NEW_NAME" -v today="$TODAY" '
    /^## \[Unreleased\]/ && !done {
      print "## [Unreleased]"
      print ""
      print "## [" ver "] - " today
      done = 1
      next
    }
    { print }
  ' "$CHANGELOG" > "$TMP_FILE"
  mv "$TMP_FILE" "$CHANGELOG"
fi

echo "Bumped version: ${CURRENT_NAME} (${CURRENT_CODE}) -> ${NEW_NAME} (${NEW_CODE})"
echo "Next steps:"
echo "  1. Review CHANGELOG.md and version.properties"
echo "  2. git add version.properties CHANGELOG.md && git commit -m \"chore(release): bump version to v${NEW_NAME}\""
echo "  3. git tag -a \"v${NEW_NAME}\" -m \"Release v${NEW_NAME}\" && git push origin --follow-tags"
