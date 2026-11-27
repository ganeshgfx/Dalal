#!/usr/bin/env bash
# release.sh — build and publish a GitHub release for Dalal
#
# Usage:
#   ./scripts/release.sh [TAG] [TITLE]
#
# Examples:
#   ./scripts/release.sh v1.0.0
#   ./scripts/release.sh v1.1.0 "Better auto-open rules"
#
# Requirements:
#   - gh (GitHub CLI) authenticated: gh auth login
#   - Android build tools on PATH (gradlew in repo root)
#
# The script will:
#   1. Validate the tag and working tree
#   2. Build a release APK via Gradle
#   3. Create and push a git tag
#   4. Create a GitHub release and upload the APK

set -euo pipefail

REPO_ROOT="$(cd "$(dirname "${BASH_SOURCE[0]}")/.." && pwd)"
cd "$REPO_ROOT"

# ── Args ──────────────────────────────────────────────────────────────────────
TAG="${1:-}"
TITLE="${2:-}"

if [[ -z "$TAG" ]]; then
    echo "Usage: $0 <tag> [title]"
    echo "  e.g. $0 v1.0.0 \"Initial release\""
    exit 1
fi

# Normalise tag: add leading 'v' if missing
if [[ "$TAG" != v* ]]; then
    TAG="v${TAG}"
fi

# Default title is the tag name
TITLE="${TITLE:-$TAG}"

# ── Preflight checks ──────────────────────────────────────────────────────────
command -v gh >/dev/null 2>&1 || { echo "ERROR: 'gh' CLI not found. Install from https://cli.github.com/"; exit 1; }
gh auth status >/dev/null 2>&1   || { echo "ERROR: not authenticated. Run: gh auth login"; exit 1; }

# Warn on dirty tree (don't block — might be intentional for testing)
if ! git diff --quiet || ! git diff --cached --quiet; then
    echo "WARNING: working tree has uncommitted changes. Proceeding anyway."
fi

# Check tag doesn't already exist remotely
if git ls-remote --tags origin "$TAG" | grep -q "$TAG"; then
    echo "ERROR: tag $TAG already exists on origin. Bump the version and retry."
    exit 1
fi

# ── Build ─────────────────────────────────────────────────────────────────────
echo "▶ Building release APK …"
./gradlew assembleRelease --quiet

APK_DIR="app/build/outputs/apk/release"
APK_FILE=$(find "$APK_DIR" -name "*.apk" | head -1)

if [[ -z "$APK_FILE" ]]; then
    echo "ERROR: No APK found in $APK_DIR after build."
    exit 1
fi

# Rename APK to include tag for clarity
RELEASE_APK="${APK_DIR}/Dalal-${TAG}.apk"
cp "$APK_FILE" "$RELEASE_APK"
echo "   APK: $RELEASE_APK"

# ── Tag ───────────────────────────────────────────────────────────────────────
echo "▶ Tagging commit as $TAG …"
git tag -a "$TAG" -m "Release $TAG" 2>/dev/null || {
    echo "   (tag $TAG already exists locally — using existing)"
}
git push origin "$TAG"

# ── Release notes ─────────────────────────────────────────────────────────────
# Auto-generate from commits since the previous tag, or use a CHANGELOG entry
PREV_TAG=$(git describe --tags --abbrev=0 "${TAG}^" 2>/dev/null || true)
if [[ -n "$PREV_TAG" ]]; then
    NOTES="## Changes since $PREV_TAG\n\n"
    NOTES+=$(git log --pretty=format:"- %s" "${PREV_TAG}..${TAG}" 2>/dev/null || echo "- Initial release")
else
    NOTES="Initial release."
fi

# ── GitHub release ────────────────────────────────────────────────────────────
echo "▶ Creating GitHub release $TAG …"
gh release create "$TAG" \
    "$RELEASE_APK" \
    --title "$TITLE" \
    --notes "$(printf '%b' "$NOTES")" \
    --verify-tag

echo ""
echo "✅ Release $TAG published."
echo "   $(gh release view "$TAG" --json url -q .url)"
