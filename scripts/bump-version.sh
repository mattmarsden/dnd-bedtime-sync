#!/usr/bin/env bash
set -euo pipefail

# Batch unreleased Changie fragments, regenerate CHANGELOG.md, and bump version.properties.
# Usage: ./scripts/bump-version.sh [auto|major|minor|patch|X.Y.Z] [--allow-empty]

ALLOW_EMPTY=false
ARG=""

for param in "$@"; do
  case "$param" in
    --allow-empty)
      ALLOW_EMPTY=true
      ;;
    -h|--help)
      echo "Usage: $0 [auto|major|minor|patch|X.Y.Z] [--allow-empty]"
      echo ""
      echo "Defaults to 'auto', computing the next SemVer version from .changes/unreleased/*.yaml."
      exit 0
      ;;
    *)
      if [[ -n "$ARG" ]]; then
        echo "Error: Unexpected argument '$param'" >&2
        echo "Usage: $0 [auto|major|minor|patch|X.Y.Z] [--allow-empty]" >&2
        exit 1
      fi
      ARG="$param"
      ;;
  esac
done

ARG="${ARG:-auto}"
ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
VERSION_FILE="$ROOT_DIR/version.properties"
CHANGIE_BIN="${CHANGIE_BIN:-changie}"

if ! command -v "$CHANGIE_BIN" >/dev/null 2>&1; then
  echo "Error: 'changie' is required but not installed on PATH." >&2
  echo "Install it via:" >&2
  echo "  brew install miniscruff/tap/changie" >&2
  echo "  go install github.com/miniscruff/changie@latest" >&2
  echo "  or download from https://github.com/miniscruff/changie/releases" >&2
  exit 1
fi

cd "$ROOT_DIR"

CURRENT_NAME="$(grep '^VERSION_NAME=' "$VERSION_FILE" | cut -d= -f2 | tr -d '[:space:]')"
CURRENT_CODE="$(grep '^VERSION_CODE=' "$VERSION_FILE" | cut -d= -f2 | tr -d '[:space:]')"

if [[ -z "$CURRENT_NAME" || ! "$CURRENT_CODE" =~ ^[0-9]+$ ]]; then
  echo "Error: Invalid VERSION_NAME ('$CURRENT_NAME') or VERSION_CODE ('$CURRENT_CODE') in $VERSION_FILE." >&2
  exit 1
fi

LATEST_CHANGIE="$("$CHANGIE_BIN" latest 2>/dev/null || true)"
LATEST_CHANGIE="${LATEST_CHANGIE#v}"
if [[ -n "$LATEST_CHANGIE" && "$LATEST_CHANGIE" != "$CURRENT_NAME" ]]; then
  echo "Error: version.properties ($CURRENT_NAME) is out of sync with latest Changie release ($LATEST_CHANGIE)." >&2
  exit 1
fi

shopt -s nullglob
UNRELEASED_FILES=("$ROOT_DIR/.changes/unreleased"/*.yaml)
shopt -u nullglob

if [[ ${#UNRELEASED_FILES[@]} -eq 0 ]]; then
  if [[ "$ARG" == "auto" ]]; then
    echo "Error: No unreleased change fragments found in .changes/unreleased/." >&2
    echo "Create one with 'changie new' before cutting a release." >&2
    exit 1
  elif [[ "$ALLOW_EMPTY" != "true" ]]; then
    echo "Error: No unreleased change fragments found in .changes/unreleased/." >&2
    echo "Create one with 'changie new', or pass --allow-empty to force an empty release entry." >&2
    exit 1
  fi
fi

case "$ARG" in
  auto|major|minor|patch)
    NEXT_TAG="$("$CHANGIE_BIN" next "$ARG")"
    NEW_NAME="${NEXT_TAG#v}"
    ;;
  *)
    CLEAN="${ARG#v}"
    if [[ ! "$CLEAN" =~ ^[0-9]+\.[0-9]+\.[0-9]+$ ]]; then
      echo "Error: Version must be auto, major, minor, patch, or SemVer X.Y.Z (got: $ARG)" >&2
      exit 1
    fi
    NEW_NAME="$CLEAN"
    ;;
esac

NEW_CODE="$((CURRENT_CODE + 1))"

if [[ "$ALLOW_EMPTY" == "true" ]]; then
  "$CHANGIE_BIN" batch "v${NEW_NAME}" --allow-no-changes=true
else
  "$CHANGIE_BIN" batch "v${NEW_NAME}" --allow-no-changes=false
fi

"$CHANGIE_BIN" merge

cat > "$VERSION_FILE" <<EOF
VERSION_NAME=${NEW_NAME}
VERSION_CODE=${NEW_CODE}
EOF

echo "Bumped version: ${CURRENT_NAME} (${CURRENT_CODE}) -> ${NEW_NAME} (${NEW_CODE})"
echo "Generated: .changes/v${NEW_NAME}.md and updated CHANGELOG.md"
if [[ ${#UNRELEASED_FILES[@]} -eq 0 ]]; then
  echo "Note: .changes/v${NEW_NAME}.md has no entries yet; add release notes and run 'changie merge' before committing."
fi
echo "Next steps:"
echo "  1. Review .changes/v${NEW_NAME}.md, CHANGELOG.md, and version.properties"
echo "  2. git add .changes CHANGELOG.md version.properties && git commit -m \"chore(release): bump version to v${NEW_NAME}\""
echo "  3. git tag -a \"v${NEW_NAME}\" -m \"Release v${NEW_NAME}\" && git push origin --follow-tags"
