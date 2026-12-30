#!/usr/bin/env bash
set -euo pipefail

# Disallowed internal tooling names in public commit messages and PR text.
PATTERNS=(
    'war ?room'
    '\bQ[0-9]{2,4}\b'
    'codex/lane-'
    '\bwr (job|retro|decide|news)'
    '\b(montu|seshat|ravn)\b'
)

if [[ $# -ne 0 ]]; then
    echo "Usage: $0 < text" >&2
    exit 2
fi

grep_args=()
for pattern in "${PATTERNS[@]}"; do
    grep_args+=(-e "$pattern")
done

status=0
grep -iE "${grep_args[@]}" || status=$?
case "$status" in
    0) exit 1 ;;
    1) exit 0 ;;
    *) exit "$status" ;;
esac
