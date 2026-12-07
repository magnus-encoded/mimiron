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
mkdir -p "$plugins" "$addon" "$fixture/artifact" "$fixture/bin" "$fixture/proc"
printf '{}\n' > "$plugins/mimiron.json"
cp "$plugins/mimiron.json" "$fixture/artifact/mimiron.json"
touch "$plugins/mimiron" "$fixture/artifact/mimiron" "$addon/Mimiron.lua"

# Isolate repository refusal checks from the checkout's branch and worktree.
cat > "$fixture/bin/git" <<'SH'
#!/usr/bin/env bash
case "$1" in
    rev-parse) echo fixture ;;
    diff|ls-files) exit 0 ;;
    *) exit 1 ;;
esac
SH
chmod +x "$fixture/bin/git"
export PATH="$fixture/bin:$PATH"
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

output=$(bash "$repo/scripts/deploy.sh" --dry-run "$fixture/artifact")
expected='Would kill pid: 101 (verified mimiron child of tehuti)'
actual=$(printf '%s\n' "$output" | grep '^Would kill pid:' || true)
if [[ "$actual" != "$expected" ]]; then
    printf 'Expected exactly:\n%s\nGot:\n%s\n' "$expected" "$actual" >&2
    exit 1
fi
[[ ! -e "$HOME/.local/share/mimiron-backups" ]]
[[ ! -e "$HOME/signal-attempt" ]]
echo 'PASS: deploy dry-run reports only the verified plugin PID'
