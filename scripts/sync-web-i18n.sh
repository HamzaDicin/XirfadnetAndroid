#!/usr/bin/env bash
# Copies the website's translation files (fr, en, ar) into i18n/web.
# Usage: scripts/sync-web-i18n.sh /path/to/xirfadnet-web-repo
# The Gradle task generateI18n then fails the build if a key or placeholder is missing in a language.
set -euo pipefail
web="${1:?path to the website repository}"
for lang in fr en ar; do
  cp "$web/src/i18n/locales/$lang.json" "$(dirname "$0")/../i18n/web/$lang.json"
done
echo "Copied fr/en/ar from $web. Somali (so.json) is not used by the app."
