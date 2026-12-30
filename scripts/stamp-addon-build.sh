#!/usr/bin/env bash
set -euo pipefail

# Writes a short build id into a Mimiron.toc: the AddOns list row shows the Title line and
# its tooltip shows Version. CI runs this on the artifact copy with the CI commit's short
# sha. The committed toc says "unknown", so a raw copy can never claim a build.
if [[ $# -ne 2 || ! $2 =~ ^[0-9a-f]{7,12}$ ]]; then
    echo "Usage: $0 <Mimiron.toc> <short-sha>" >&2
    exit 2
fi
toc=$1
sha=$2
if ! grep -q '^## Title: Mimiron (build unknown)$' "$toc" || ! grep -q '^## Version: unknown$' "$toc"; then
    echo 'toc is not the unstamped committed form' >&2
    exit 1
fi
sed -i -e "s/^## Title: Mimiron (build unknown)\$/## Title: Mimiron (build $sha)/" \
    -e "s/^## Version: unknown\$/## Version: $sha/" "$toc"
