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

## 2–4. Install both, restart only Mimiron, and verify

- NEVER kill the tehuti pid; it drops the player into Plasma. Restart only Mimiron.
- Never touch `WTF/` or SavedVariables. The player runs `/reload` in game.
- If the strip format changed, the link stays down until the player's `/reload`.
- Log checks read only status, focus and error lines, never message content.
- After a partial failure, use the restore commands printed by the script to restore both
  the binary and add-on from `~/.local/share/mimiron-backups/`. Restart only Mimiron
  (check its comm is `mimiron` and its parent's comm is `tehuti` before signalling),
  then have the player `/reload`. Fix the cause before rerunning the script; each run
  keeps unique backups, so a retry cannot overwrite the earlier rollback copy.

```sh
./scripts/deploy.sh <scratch>/ci-<id>
```

`./scripts/deploy.sh --dry-run <ci-artifact-dir>` runs every refusal check and prints planned backups, installs, copies and verified plugin PID kills without changing anything.

## Tehuti updates (the owner restarts)

- Test releases (most new protocol features) need `TEHUTI_CHANNEL=prerelease tehuti-update`. Plain
  `tehuti-update` installs only promoted releases, and silently installs nothing newer.
- Tehuti restarts only when the owner logs out of the desktop or reboots; restarting WoW or Moonlight
  doesn't count. Check that it took: `readlink /proc/$(pgrep -x tehuti)/exe` must end in `tehuti`, not
  `tehuti.prev`, and `~/.local/lib/tehuti/tehuti --version` gives the installed version.
