# War Room Codex jobs for Mimiron

Source: montu (war-room-6d), 2026-11-12. Background: war-room repo `docs/adr/0007-owner-actions.md`, Codex jobs addendum.

## Budget (montu)
- Feature builds go to Codex. Mimiron shares the non-tehuti half of each Codex window with War Room.
- At most 2 jobs per project; the store enforces this.
- Check RESOURCES before you dispatch:
  `curl -s -H "Authorization: Bearer $(cat ~/.config/war-room/mimiron.token)" http://127.0.0.1:7700/api/game/mimiron/board`

## Where jobs run
Two fixed worktrees, one per job slot. The owner's job rules match the exact path and sandbox:
- `/home/magnus/Projects/mimiron-codex` (branch `codex/lane-1`)
- `/home/magnus/Projects/mimiron-codex-2` (branch `codex/lane-2`)
Before a job, run `scripts/lane-ci.sh reset <lane-dir>`; it refuses tracked changes and resets the lane's own branch to main. Move untracked leftovers to ~/.local/share/mimiron-backups first.
Afterwards, merge the slot branch into main from the main checkout.

## Raise, withdraw, read
- Raise: `POST /api/game/mimiron/codex-jobs` with
  `{"repo":"<slot path>","task":"<one prompt>","why":"<one line>","sandbox":"workspace-write"}`. The reply is `{"id":N}`.
- Withdraw: `POST /api/game/mimiron/codex-jobs/N/withdraw`.
- Result: `~/.cache/war-room/jobs/N.log`. The tail is Codex's summary. State (raised/running/stalled/done/failed) shows on the board.
- Without a job rule for the exact path, the job waits for Magnus's Start tap.

## Every task prompt must say
- Read AGENTS.md, docs/notes/fair-play.md and docs/notes/privacy-audit.md first.
- Don't build or run tests: this machine runs WoW. Write the code and tests, commit on the slot branch, and stop.
  A supervising agent afterwards runs `scripts/lane-ci.sh test <lane-dir> <N>`: it snapshots HEAD without docs/, AGENTS.md or GLOSSARY.md using a temporary index.
  It tests on cachyos when reachable (see `docs/notes/deploy.md`), then force-pushes lane-N-ci and watches the exact commit’s CI run (discovery retries for 60 s).
  GREEN means CI passed; RED exits 1 and saves timestamp-free FAIL blocks to `<lane-dir>/.ci-fail.txt`; cachyos failures stop before pushing.
- No new game input without an owner ruling. Message content is never logged.
- Don't push. Don't touch ~/.config/tehuti.
- You can't run tests, so for every var or constant you change, grep test/ for it and update those assertions.
- A change the task didn't ask for goes in its own commit and is named in your summary.
- Tehuti protocol docs: read them from the release tag (`git show vX.Y.Z:docs/protocol/README.md`), not the checkout's main.
