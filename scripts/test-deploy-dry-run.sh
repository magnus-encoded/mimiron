#!/usr/bin/env bash
set -euo pipefail

# CI-only: never exercise deployment against the player's gaming session.
[[ ${CI:-} == true ]] || { echo 'Run this test in CI only.' >&2; exit 1; }
repo=$(cd -- "$(dirname -- "${BASH_SOURCE[0]}")/.." && pwd)
fixture=$(mktemp -d)
trap 'rm -rf -- "$fixture"' EXIT
export HOME="$fixture/home"
plugins="$HOME/.config/tehuti/plugins"
addon="$HOME/Games/battlenet/drive_c/World of Warcraft/_forever_/Interface/AddOns/Mimiron"
mkdir -p "$plugins" "$addon" "$fixture/artifact/addon/Mimiron" "$fixture/proc"
printf '{}\n' > "$plugins/mimiron.json"
cp "$plugins/mimiron.json" "$fixture/artifact/mimiron.json"
touch "$plugins/mimiron" "$fixture/artifact/mimiron" "$addon/Mimiron.lua"
touch "$fixture/artifact/addon/Mimiron/Mimiron.lua"
cp "$repo/addon/Mimiron/Mimiron.toc" "$fixture/artifact/addon/Mimiron/Mimiron.toc"
bash "$repo/scripts/stamp-addon-build.sh" "$fixture/artifact/addon/Mimiron/Mimiron.toc" 7cce332
printf '7cce332\n' > "$fixture/artifact/BUILD"
good_toc="$fixture/good.toc"
cp "$fixture/artifact/addon/Mimiron/Mimiron.toc" "$good_toc"

export MIMIRON_DRY_RUN_PROC_ROOT="$fixture/proc"
# Bash's kill is a builtin: override it in the child shell as a hard backstop.
cat > "$fixture/no-signals.bash" <<'SH'
kill() {
    echo 'Unexpected signal attempt' > "$HOME/signal-attempt"
    return 1
}
SH
export BASH_ENV="$fixture/no-signals.bash"
process() {
    mkdir -p "$fixture/proc/$1"
    printf '%s\n' "$2" > "$fixture/proc/$1/comm"
    printf 'PPid:\t%s\n' "$3" > "$fixture/proc/$1/status"
}
process 100 tehuti 1
process 101 mimiron 100
process 102 unrelated 100
process 103 mimiron 104
process 104 shell 1
process 105 mimiron 999

output=$(bash "$repo/scripts/deploy.sh" --dry-run "$fixture/artifact" 7cce332)
expected='Would kill pid: 101 (verified mimiron child of tehuti)'
actual=$(printf '%s\n' "$output" | grep '^Would kill pid:' || true)
if [[ "$actual" != "$expected" ]]; then
    printf 'Expected exactly:\n%s\nGot:\n%s\n' "$expected" "$actual" >&2
    exit 1
fi
grep -qx 'Add-on build id from the artifact toc: 7cce332' <<< "$output"
grep -q "^Would copy add-on from the artifact: .*$fixture/artifact/addon/Mimiron/Mimiron.toc" <<< "$output"
# Refusals: each must exit non-zero with its own message. $1 is the message, the rest the extra arguments.
toc="$fixture/artifact/addon/Mimiron/Mimiron.toc"
refuse() {
    local message=$1 err
    shift
    if err=$(bash "$repo/scripts/deploy.sh" "$@" 2>&1 >/dev/null); then
        echo "Expected a refusal: $message" >&2
        exit 1
    fi
    if [[ $err != *"$message"* ]]; then
        printf 'Expected message %q, got:\n%s\n' "$message" "$err" >&2
        exit 1
    fi
}
reset() { cp "$good_toc" "$toc"; printf '7cce332\n' > "$fixture/artifact/BUILD"; }
dry=(--dry-run "$fixture/artifact")
refuse 'usage:' --dry-run "$fixture/artifact"
refuse 'is not the expected build' "${dry[@]}" 1111111
refuse 'is not the expected build' "${dry[@]}" 7cce3320
printf '1111111\n' > "$fixture/artifact/BUILD"
refuse 'BUILD file is missing or differs' "${dry[@]}" 7cce332
rm "$fixture/artifact/BUILD"
refuse 'BUILD file is missing or differs' "${dry[@]}" 7cce332
reset
cp "$repo/addon/Mimiron/Mimiron.toc" "$toc"
refuse 'is not stamped with a build id' "${dry[@]}" 7cce332
reset
sed -i 's/^## Title: Mimiron (build 7cce332)$/## Title: Mimiron (build 8dde443)/' "$toc"
refuse 'is not stamped with a build id' "${dry[@]}" 7cce332
reset
sed -i 's/^## Version: 7cce332$/## Version: 7CCE332/' "$toc"
refuse 'is not stamped with a build id' "${dry[@]}" 7cce332
reset
sed -i 's/^## Version: 7cce332$/## Version: 7cce33/' "$toc"
refuse 'is not stamped with a build id' "${dry[@]}" 7cce332
reset
sed -i 's/^## Version: 7cce332$/## Version: 7cce3321234567/' "$toc"
refuse 'is not stamped with a build id' "${dry[@]}" 7cce332
reset
printf '## Version: 7cce332\n' >> "$toc"
refuse 'exactly one Version line' "${dry[@]}" 7cce332
reset
mv "$fixture/artifact/addon/Mimiron/Mimiron.lua" "$fixture/lua.hold"
refuse 'artifact holds no add-on' "${dry[@]}" 7cce332
mv "$fixture/lua.hold" "$fixture/artifact/addon/Mimiron/Mimiron.lua"
# A real (not dry) refusal must exit before any backup directory is made.
printf '1111111\n' > "$fixture/artifact/BUILD"
refuse 'BUILD file is missing or differs' "$fixture/artifact" 7cce332
printf '7cce332\n' > "$fixture/artifact/BUILD"
refuse 'is not the expected build' "$fixture/artifact" 8dde443
[[ ! -e "$HOME/.local/share/mimiron-backups" ]]
reset
rm -r "$fixture/artifact/addon"
refuse 'artifact holds no add-on' "${dry[@]}" 7cce332
[[ ! -e "$HOME/.local/share/mimiron-backups" ]]
[[ ! -e "$HOME/signal-attempt" ]]
echo 'PASS: deploy dry-run reports only the verified plugin PID'
