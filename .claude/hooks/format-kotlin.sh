#!/usr/bin/env bash
# PostToolUse hook: after Claude edits a .kt/.kts file under a module's src/, run that module's formatKotlin.
# Reads the hook JSON on stdin. Only module sources are linted (parz.ktlint covers src/**), so other files are skipped.
set -euo pipefail
root="$(cd "$(dirname "$0")/../.." && pwd)"
file="$(jq -r '.tool_response.filePath // .tool_input.file_path // empty')"
case "$file" in *.kt|*.kts) ;; *) exit 0 ;; esac
case "$file" in "$root"/*/src/*) ;; *) exit 0 ;; esac
module_dir="${file%%/src/*}"
[ -f "$module_dir/build.gradle.kts" ] || exit 0
rel="${module_dir#"$root"/}"
case "$rel" in build-logic*) exit 0 ;; esac
cd "$root"
./gradlew ":${rel//\//:}:formatKotlin" -q >/dev/null
