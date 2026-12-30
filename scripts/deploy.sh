#!/usr/bin/env bash
set -euo pipefail

dry_run=false
if [[ ${1:-} == --dry-run ]]; then
    dry_run=true
    shift
fi
if [[ $# != 2 ]]; then
    echo "usage: $0 [--dry-run] <ci-artifact-dir> <expected-build-id>" >&2
    echo '  <ci-artifact-dir> holds mimiron, mimiron.json and addon/; <expected-build-id> is the CI snapshot short sha (7-12 hex)' >&2
    exit 2
fi
artifact=$(cd -- "$1" && pwd)
expected=$2
src="$artifact/addon/Mimiron"
plugins="$HOME/.config/tehuti/plugins"
addon="$HOME/Games/battlenet/drive_c/World of Warcraft/_forever_/Interface/AddOns/Mimiron"
backups="$HOME/.local/share/mimiron-backups"

# All refusal checks precede backups, installs and process signals.
if ! cmp -s -- "$artifact/mimiron.json" "$plugins/mimiron.json"; then
    echo 'manifest differs: the tehuti config owner must install it first' >&2
    exit 1
fi
if [[ ! -f "$artifact/mimiron" || ! -f "$plugins/mimiron" || ! -d "$addon" ]]; then
    echo 'missing artifact binary, installed binary or installed add-on directory: stop' >&2
    exit 1
fi
# The add-on comes from the artifact, stamped by CI with the id of the commit that built the binary.
shopt -s nullglob
addon_files=("$src"/*.lua "$src"/*.toc)
shopt -u nullglob
toc_listed=false
lua_listed=false
for file in "${addon_files[@]}"; do
    [[ $file == "$src/Mimiron.toc" ]] && toc_listed=true
    [[ $file == *.lua ]] && lua_listed=true
done
if ! "$toc_listed" || ! "$lua_listed"; then
    echo 'artifact holds no add-on (addon/Mimiron with Mimiron.toc and Lua files): stop' >&2
    exit 1
fi
toc="$src/Mimiron.toc"
if [[ $(grep -c '^## Version:' "$toc") != 1 ]]; then
    echo 'artifact add-on toc must hold exactly one Version line: stop' >&2
    exit 1
fi
sha=$(sed -n 's/^## Version: \([0-9a-f]\{7,12\}\)$/\1/p' "$toc")
if [[ -z $sha ]] || ! grep -qx "## Title: Mimiron (build $sha)" "$toc"; then
    echo 'artifact add-on toc is not stamped with a build id: stop' >&2
    exit 1
fi
if [[ ! -f "$artifact/BUILD" ]] || [[ $(cat -- "$artifact/BUILD") != "$sha" ]]; then
    echo 'artifact BUILD file is missing or differs from the add-on toc id: stop' >&2
    exit 1
fi
if [[ $expected != "$sha" ]]; then
    echo "artifact build $sha is not the expected build $expected: stop" >&2
    exit 1
fi
# A fixture root is accepted only for previews; real deploys always inspect /proc.
proc_root=/proc
if "$dry_run"; then
    proc_root=${MIMIRON_DRY_RUN_PROC_ROOT:-/proc}
fi
proc_pid() {
    printf '%s\n' "${1##*/}"
}

# Check both comm fields and the actual parent relationship, never a command line.
is_plugin() {
    local pid=$1 parent
    [[ -r $proc_root/$pid/comm && $(cat "$proc_root/$pid/comm") == mimiron ]] || return 1
    parent=$(awk '/^PPid:/ {print $2}' "$proc_root/$pid/status") || return 1
    [[ -r $proc_root/$parent/comm && $(cat "$proc_root/$parent/comm") == tehuti ]]
}

if "$dry_run"; then
    # A placeholder keeps the preview read-only: mktemp runs only on real deploys.
    backup_dir="$backups/deploy-$sha-<unique>"
    printf 'Would create backup directory: %q (unique per deployment)\n' "$backup_dir"
    printf 'Would backup binary: cp -p -- %q %q\n' "$plugins/mimiron" "$backup_dir/mimiron"
    printf 'Would create add-on backup directory: %q\n' "$backup_dir/addon"
    printf 'Would backup add-on: cp -p --'
    printf ' %q' "$addon"/* "$backup_dir/addon/"
    printf '\nWould install binary: install -m 755 -- %q %q\n' "$artifact/mimiron" "$plugins/mimiron"
    printf 'Would copy add-on from the artifact: cp --'
    printf ' %q' "${addon_files[@]}" "$addon/"
    printf '\n'
    printf 'Add-on build id from the artifact toc: %s\n' "$sha"
    for proc in "$proc_root"/[0-9]*; do
        pid=$(proc_pid "$proc")
        if is_plugin "$pid"; then
            if is_plugin "$pid"; then
                printf 'Would kill pid: %s (verified mimiron child of tehuti)\n' "$pid"
            fi
        fi
    done
    printf 'Would wait 5 seconds and verify the replacement process.\n'
    printf 'Would append deployment outcome to: %q\n' "$backups/deployed.log"
    exit 0
fi

mkdir -p -- "$backups"
backup_dir=$(mktemp -d -- "$backups/deploy-$sha-$(date -u +%Y%m%dT%H%M%S%N)-XXXXXX")
binary_backup="$backup_dir/mimiron"
addon_backup="$backup_dir/addon"
cp -p -- "$plugins/mimiron" "$binary_backup"
mkdir -- "$addon_backup"
cp -p -- "$addon"/* "$addon_backup/"
# Arm recovery only after both rollback copies are complete, before any install.
restore_on_error() {
    local status=$?
    trap - ERR
    echo 'deployment failed; restore both files with:' >&2
    printf 'install -m 755 -- %q %q\n' "$binary_backup" "$plugins/mimiron" >&2
    printf 'cp -p -- %q/* %q/\n' "$addon_backup" "$addon" >&2
    echo 'Then restart only Mimiron (verify its tehuti parent); the player runs /reload.' >&2
    exit "$status"
}
trap restore_on_error ERR
install -m 755 -- "$artifact/mimiron" "$plugins/mimiron"
cp -- "${addon_files[@]}" "$addon/"

# A verified replacement must have started after both installs.
ticks=$(getconf CLK_TCK)
installed_at=$(awk -v ticks="$ticks" '{printf "%.0f", int($1 * ticks)}' /proc/uptime)
for proc in "$proc_root"/[0-9]*; do
    pid=$(proc_pid "$proc")
    if is_plugin "$pid"; then
        # Recheck immediately before signalling; never signal the parent.
        if is_plugin "$pid"; then
            kill -- "$pid" || [[ ! -d $proc_root/$pid ]]
        fi
    fi
done
sleep 5
verified=false
for proc in "$proc_root"/[0-9]*; do
    pid=$(proc_pid "$proc")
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
    outcome=RUNS_NEW
    echo "$outcome"
else
    outcome=unverified
    echo 'unverified: starts on next WoW focus'
fi
printf '%s\t%s\t%s\n' "$sha" "$outcome" "$artifact" >> "$backups/deployed.log"
