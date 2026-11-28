#!/usr/bin/env bash
set -euo pipefail

if [[ $# != 1 ]]; then
    echo "usage: $0 <ci-artifact-dir>" >&2
    exit 2
fi
artifact=$(cd -- "$1" && pwd)
repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
cd -- "$repo"
sha=$(git rev-parse --short main)
plugins="$HOME/.config/tehuti/plugins"
addon="$HOME/Games/battlenet/drive_c/World of Warcraft/_forever_/Interface/AddOns/Mimiron"
backups="$HOME/.local/share/mimiron-backups"

# All refusal checks precede backups, installs and process signals.
if ! cmp -s -- "$artifact/mimiron.json" "$plugins/mimiron.json"; then
    echo 'manifest differs: send it to seshat before deploying' >&2
    exit 1
fi
[[ -f "$artifact/mimiron" && -f "$plugins/mimiron" && -d "$addon" ]]
if ! git diff --quiet main -- addon ||
   [[ -n $(git ls-files --others --exclude-standard -- addon) ]]; then
    echo 'working tree add-on differs from main: stop' >&2
    exit 1
fi
# Refuse to overwrite an earlier rollback copy for this main commit.
binary_backup="$plugins/mimiron.bak-pre-$sha"
addon_backup="$backups/addon-pre-$sha"
if [[ -e "$binary_backup" || -e "$addon_backup" ]]; then
    echo "backup already exists for $sha: stop" >&2
    exit 1
fi

# Check both comm fields and the actual parent relationship, never a command line.
is_plugin() {
    local pid=$1 parent
    [[ -r /proc/$pid/comm && $(cat "/proc/$pid/comm") == mimiron ]] || return 1
    parent=$(awk '/^PPid:/ {print $2}' "/proc/$pid/status") || return 1
    [[ -r /proc/$parent/comm && $(cat "/proc/$parent/comm") == tehuti ]]
}

cp -p -- "$plugins/mimiron" "$binary_backup"
mkdir -p -- "$backups"
mkdir -- "$addon_backup"
cp -p -- "$addon"/* "$addon_backup/"
install -m 755 -- "$artifact/mimiron" "$plugins/mimiron"
cp -- addon/Mimiron/*.lua addon/Mimiron/*.toc "$addon/"

# A verified replacement must have started after both installs.
ticks=$(getconf CLK_TCK)
installed_at=$(awk -v ticks="$ticks" '{printf "%.0f", $1 * ticks}' /proc/uptime)
for proc in /proc/[0-9]*; do
    pid=${proc##*/}
    if is_plugin "$pid"; then
        # Recheck immediately before signalling; never signal the parent.
        if is_plugin "$pid"; then
            kill -- "$pid" || [[ ! -d /proc/$pid ]]
        fi
    fi
done
sleep 5
verified=false
for proc in /proc/[0-9]*; do
    pid=${proc##*/}
    if is_plugin "$pid"; then
        started=$(awk '{print $22}' "$proc/stat") || continue
        if (( started > installed_at )) &&
           cmp -s -- "$proc/exe" "$plugins/mimiron"; then
            verified=true
            break
        fi
    fi
done
if "$verified"; then
    echo RUNS_NEW
else
    echo 'unverified: starts on next WoW focus'
fi
printf '%s\n' "$sha" >> "$backups/deployed.log"
