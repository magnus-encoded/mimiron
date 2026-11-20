# Battle.net Launcher ignores the controller

Diagnosed 2026-11-12, read-only, while WoW was running. tehuti `0.0.0 (9a181c791)`; source read at that commit in `~/Projects/tehuti`.

## Cause

The launcher matches no tehuti context, so it falls back to the global `*` context. That context grabs the pad and turns its buttons into keys. The launcher never sees a gamepad that moves.

1. **Same app_id, different title.** Both windows reach tehuti through xwayland-satellite as `steam_proton`. The titles differ, as the log's `key delivered` lines show for `app_id=Some("steam_proton")`:
   - `World of Warcraft`: 1516 lines, including today after launcher Play (14:24Z).
   - `Battle.net`: 77 lines, from 2026-11-04 to 2026-11-11T17:11:05Z.
   - `Battle.net - Friends`: 2 lines.
   - `BattleNet - Wine Desktop`: last seen 2026-11-03T15:17Z.

   The screenshot (`~/Pictures/Screenshots/Screenshot-2026-11-12_15-17-35-451894885.png`) shows the bar chip `steam_proton · Battle.net`, which is the raw app_id. WoW's chip shows the context label "World of Warcraft". There is no window class: the windows reach tehuti as Wayland toplevels via xwayland-satellite, so tehuti matches on app_id and title only.
2. **The only steam_proton context is titled.** `~/.config/tehuti/steam_proton/context.toml` has `title = "World of Warcraft"` (added after `context.toml.bak-title`), `[pad] passthrough = true, virtual = true`. `own_context` in `crates/core/src/lib.rs:661-675` first tries an exact title match and then the first *untitled* context for the app_id. There is no untitled steam_proton context, and launcher ancestry finds nothing either: it was started from `net.lutris.battlenet-1.desktop` → `~/.local/bin/battlenet`, and no context has that id. `docs/contexts.md:33-38` says a titled context "never matches other titles". The launcher therefore gets only the global context.
3. **The global context grabs and translates the pad.** `global/context.toml` has no `[pad]` block and maps south→Enter, east→Escape, west→Backspace, north→Space, D-pad→arrows, select→Escape.
   - `State::passthrough()` (`lib.rs:84`) is false there, so `sync_pad_grab` (`compositor/src/main.rs:978-985`) keeps the physical pad EVIOCGRAB'd (`set_passthrough`, `controller.rs:968-979`).
   - `sync_mirrors` (`controller.rs:312-360`) parks the Tehuti virtual pad "hidden and at rest": it stays plugged in but never moves.
   - The log shows the effect. Key deliveries to the `Battle.net` window are all keyboard keys: Down 34, Up 15, Right 15, Left 7, Enter 3, Escape 2, Backspace 1. These are pad presses turned into keys. The Chromium-based launcher mostly ignores arrow keys, so to the owner it looks like nothing happens.
4. **What Wine sees right now** (`fuser`): `winedevice.exe` (pid 2015611) holds both `/dev/input/event9` (Xbox Series pad, also held by tehuti) and `event21` ("Tehuti virtual pad"). The launcher and WoW share one prefix and one winebus. In the launcher, event9 is grabbed (no events reach Wine) and event21 is parked at rest, so the launcher's own controller support has nothing to read.
5. **Mimiron is not the cause.**
   - The manifest (`plugins/mimiron.json`) runs Mimiron for app_id `steam_proton`, so it does receive the launcher's focus.
   - `in-game?` (`src/mimiron/main.clj:19-20`) needs the exact title `World of Warcraft`. For `Battle.net`, `shown` returns `[[] nil]`, and `sync!` sends `pad_overrides` with an empty list. Mimiron holds back no buttons and does not route speech there.
   - Mimiron's overrides only matter while a virtual pad is presented, and the launcher has none.

## Side findings (stale facts)

- `main.clj:153-154` sets `:launcher` only for the title `BattleNet - Wine Desktop`, which was last seen 2026-11-03. The "Start WoW with wow-forever" status therefore never shows. The advice is also outdated: WoW is running now as `Wow.exe -launcherlogin` (started 15:18:34 local), meaning it was launched with the launcher's Play button, and its window is titled `World of Warcraft`, so Mimiron's gate passes. `~/.local/bin/battlenet` no longer uses a Wine virtual desktop.
- `~/Games/battlenet/AGENTS.md` ("Always launch with wow-forever", "Play … title is then BattleNet - Wine Desktop") is stale for the same reason. Its owner should update it.

## Proposed fix

### tehuti (seshat installs; draft in this repo)

Draft: `docs/notes/seshat-battlenet-context.toml` → `~/.config/tehuti/battlenet/context.toml`. It defines a second steam_proton context titled `Battle.net` with `[pad] passthrough = true, virtual = true` and `push_to_talk = ["record"]`, the same pad handling WoW gets. In the launcher, tehuti then mirrors the physical pad onto the Tehuti virtual pad, and the launcher's own controller navigation can read it. Guide stays with tehuti, and a long View hold takes the pad back.

- **Why `virtual` rather than plain passthrough:** with plain passthrough the parked virtual pad stays plugged in at rest beside the ungrabbed physical pad, and the shared winebus would see two controllers.
- **Validated:** `tehuti --check-config` on a scratch copy of `global/`, `steam_proton/` and the draft gives 0 errors and no warnings for the draft. The global context's existing reserved-verb warnings are unrelated.
- **Optional:** a twin context for `Battle.net - Friends`, since titles match exactly. The draft's footer describes it.
- **Untitled alternative, rejected:** an untitled steam_proton fallback would also catch other Proton games (`Brood War` appears in the log).
- **Unverified:** that the launcher's controller support works under Wine with a uinput pad. WoW reads the same virtual pad through the same prefix, so it probably does. The owner confirms by pressing the D-pad in the launcher after seshat installs the context.

### Mimiron

The controller fix needs no Mimiron change: overrides are already empty outside WoW. Housekeeping, low priority:

- Update or drop the stale `:launcher` branch (`main.clj:153-154`, `177`). Launcher Play now works, so "Start WoW with wow-forever" is wrong advice. Either delete the branch, or match `Battle.net` with no status. Any change needs the usual remote build and test, not on rog-cachy.
- After seshat installs the context, Mimiron still gets launcher focus/speech as before. Its `in-game?` gate keeps it inert there. The new context does not change how speech is handled in the launcher.
