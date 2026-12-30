#!/usr/bin/env bash
set -euo pipefail

repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
dir=$(mktemp -d)
trap 'rm -rf -- "$dir"' EXIT
cp -- "$repo/addon/Mimiron/Mimiron.toc" "$dir/Mimiron.toc"
bash "$repo/scripts/stamp-addon-build.sh" "$dir/Mimiron.toc" abc1234
grep -qx '## Title: Mimiron (build abc1234)' "$dir/Mimiron.toc"
grep -qx '## Version: abc1234' "$dir/Mimiron.toc"
# Stamping twice, or a bad id, must refuse rather than write a wrong build.
if bash "$repo/scripts/stamp-addon-build.sh" "$dir/Mimiron.toc" def5678 2>/dev/null; then exit 1; fi
cp -- "$repo/addon/Mimiron/Mimiron.toc" "$dir/Mimiron.toc"
if bash "$repo/scripts/stamp-addon-build.sh" "$dir/Mimiron.toc" 'x;y' 2>/dev/null; then exit 1; fi
grep -qx '## Version: unknown' "$dir/Mimiron.toc"
echo ok
