# Deploying Mimiron to the live setup

Run this after something lands on `main` (standing go, see memory `restart-mimiron-at-will`).
Never build or run tests on this machine (rog-cachy): it causes input lag in game. Build and test on
CI (default; the workflow runs `clojure -M:test` before `./build-native`) or on the `cachyos` host.

## 0. Test the exact merged main commit on cachyos (before CI)

Before the CI push, run the full suite on `cachyos` against the exact merged `main` commit being
deployed (`git rev-parse main`), not the branch that was reviewed. A merge once broke an auction test that
passed on the branch.

```sh
git archive main | ssh cachyos 'rm -rf ~/mimiron-test && mkdir -p ~/mimiron-test && tar -x -C ~/mimiron-test'
ssh cachyos 'cd ~/mimiron-test && clojure -M:test'      # must pass before step 1
```

If cachyos is unreachable, a green CI run on a code-only commit stands in, but only if its tree
equals `main` minus docs: `git diff --quiet <ci-sha> main -- . ':!docs' ':!AGENTS.md' ':!GLOSSARY.md'
':!.claude' ':!.ignore'` exits 0. Name that run in the report.

## 1. Build: CI from a code-only branch (default)

`main` carries local-only docs (`docs/`, `AGENTS.md`, `GLOSSARY.md`); never push it. Make one commit on
`ci/integrate` whose tree is `main` minus those paths, and push only that branch:

```sh
cd ~/Projects/mimiron
git fetch -q origin && git rev-parse ci/integrate origin/ci/integrate   # must match, or the push is rejected
git diff --stat ci/integrate main -- . ':!docs' ':!AGENTS.md' ':!GLOSSARY.md'   # what this deploy ships
export GIT_INDEX_FILE=$(mktemp -u)          # temporary index; the working tree is untouched
git read-tree main
git rm -r --cached -q docs AGENTS.md GLOSSARY.md
T=$(git write-tree)
git ls-tree -r --name-only $T | grep -E '^(docs/|AGENTS|GLOSSARY)'   # must print nothing
C=$(printf 'Sync code from main <sha>: <summary>\n' | git commit-tree $T -p ci/integrate)
unset GIT_INDEX_FILE
git branch -f ci/integrate $C && git push origin ci/integrate
gh run list -b ci/integrate -L 1 --json databaseId,headSha   # headSha must be $C; right after the
                                             # push the list can still show the previous run, so retry
gh run watch <id> --exit-status              # tests, native-image, initialize smoke test (~3 min)
gh run download <id> -n mimiron -D <scratch>/ci-<id>
```

## 1b. Build: the cachyos host (if CI isn't available)

`ssh cachyos` (Tailscale 100.89.201.77, user dizzi90; see `~/.ssh/config`). Needs `clojure` and GraalVM
`native-image` there. Send the code-only tree (`git archive $C | ssh cachyos 'mkdir -p ~/mimiron-build && tar -x -C ~/mimiron-build'`),
run `clojure -M:test && ./build-native` there, then `scp cachyos:mimiron-build/mimiron <scratch>/`. Not used yet: check
the toolchain exists on the host before relying on it.

## 2. Install the plugin binary

Tehuti launches `~/.config/tehuti/plugins/mimiron` (manifest `mimiron.json` next to it; it rarely
changes, and seshat owns the rest of `~/.config/tehuti`, so touch only the binary).

```sh
P=~/.config/tehuti/plugins
diff <scratch>/ci-<id>/mimiron.json $P/mimiron.json   # artifact ships the manifest; if it differs, send it to seshat
cp -p $P/mimiron $P/mimiron.bak-pre-<sha>
install -m 755 <scratch>/ci-<id>/mimiron $P/mimiron
```

## 3. Restart only the plugin

```sh
pgrep -ax mimiron                  # use -x: `pgrep -f` also matches your own shell
ps -o pid,ppid,args -p <pid>       # ppid must be the tehuti pid (`pgrep -ax tehuti`)
[ "$(cat /proc/<pid>/comm)" = mimiron ] && kill <pid>
                                   # NEVER the tehuti pid (/home/magnus/.local/lib/tehuti/tehuti):
                                   # killing it drops the player into Plasma and a long queue
```

Tehuti restarts it within about 100 ms if WoW has focus (log: `plugin restart scheduled ... reason="plugin
stdout closed"`, then `restart backoff`), otherwise on the next WoW focus. Confirm:

```sh
pgrep -ax mimiron                                          # new pid, ppid = tehuti
cmp /proc/<newpid>/exe ~/.config/tehuti/plugins/mimiron    # runs the new binary
L=$(grep -an 'plugin restart backoff' ~/.local/state/tehuti/session.log | tail -1 | cut -d: -f1)
tail -n +$L ~/.local/state/tehuti/session.log | grep -av delivered | grep -aiE 'plugin|focus|error'
```

Verify the new plugin started: there must be a mimiron pid whose start time is after the install
(`ps -o pid,lstart -p <newpid>` against the `install` time). If no pid appears because WoW isn't focused,
report "unverified: starts on next WoW focus" instead of claiming success.

Read lines in file order (stderr lines such as `mimiron: error ...` have no timestamp, so don't filter
by time). Read only status, focus and error-class lines; never message content.

## 4. Add-on files

Installed add-on: `~/Games/battlenet/drive_c/World of Warcraft/_forever_/Interface/AddOns/Mimiron`.

```sh
D="$HOME/Games/battlenet/drive_c/World of Warcraft/_forever_/Interface/AddOns/Mimiron"
git diff --quiet main -- addon || echo "working tree add-on differs from main: stop"   # you copy from the working tree
diff -rq addon/Mimiron "$D"
B=~/.local/share/mimiron-backups/addon-pre-<sha>; mkdir -p $B && cp -p "$D"/* $B/
cp addon/Mimiron/*.lua addon/Mimiron/*.toc "$D"/
```

Copy only. Never touch `WTF/` or SavedVariables. The player runs `/reload` in game.

If the strip format changed (version byte in `addon/Mimiron/Link.lua` vs `src/mimiron/link.clj`), the old
add-on and new plugin can't read each other: install the binary and copy the add-on back to back before
the restart in step 3, and tell the player the link stays down until their `/reload`.

## Tehuti updates (the owner restarts)

- Test releases (most new protocol features) need `TEHUTI_CHANNEL=prerelease tehuti-update`. Plain
  `tehuti-update` installs only promoted releases, and silently installs nothing newer.
- Tehuti restarts only when the owner logs out of the desktop or reboots; restarting WoW or Moonlight
  doesn't count. Check that it took: `readlink /proc/$(pgrep -x tehuti)/exe` must end in `tehuti`, not
  `tehuti.prev`, and `~/.local/lib/tehuti/tehuti --version` gives the installed version.
