# Landscape: Mimiron, Tehuti, WoW Forever

Orientation note, 2026-11-03. Pointers, not copies.

## 1. Tehuti

- What: "a desktop environment you drive with a game controller and your voice" -
  a Rust Wayland compositor (DRM/GBM/GLES, pixman fallback) with Whisper speech.
- Source: `/home/magnus/Projects/tehuti` (origin `git@github.com:magnus-encoded/tehuti.git`;
  also a `kitty-upstream` remote). Related: `~/Projects/tehuti-salvage` (old prototypes),
  `~/use-tehuti`.
- Crates: `crates/core` (plugin host in `crates/core/src/plugin.rs`, `dispatch/`, `bar.rs`
  powerline, `speech.rs`), `crates/protocol`, `crates/compositor`.

### Plugin mechanism today (protocol v0)
- Decision record: `tehuti/docs/adr/0003-plugin-protocol.md` (accepted 2026-10-12).
  Principle: core does fast work; plugins only decide. Speed-sensitive rules are
  declared ahead of time and applied by the core, never asked per press.
- Spec: `tehuti/docs/protocol/README.md`; manifest schema `tehuti/docs/protocol/manifest.schema.json`.
- Loading: manifests placed in `<context-directory>/plugins/`; compositor started as
  `tehuti <context-directory> <application> ...`. Manifest names `executable`, `app_ids`,
  `events`, `start` (e.g. `on_focus`), `permissions`.
- Transport: separate process, JSON-RPC 2.0, one JSON line per message over stdio,
  stderr for logs, 64 KiB line cap. Strict: unknown fields from plugins drop the line.
- Handshake: core sends `initialize` (protocol_version 0, encoding json, core_version,
  reserved `options`); plugin replies with events wanted. 2 s deadline.
- Events: `button` and `speech` are requests (reply = action list, empty = decline,
  ~2 s timeout, shorter for buttons); `focus` is a notice. Plugins can push `actions`
  notices or `submit_actions` requests (advertised in `options.action_submission`).
- Actions (permission-gated): `key`, `text`, `launch`, `close`, `notice`, `quit`, ...
  Some are core-reserved; rejections come back as `action_rejected` / error -32602.
- Supervision: 10 ms checks, exponential restart backoff 100 ms to 30 s.
- Example plugin: `tehuti/examples/plugins/east-to-tab.{json,py}`.

### Direction
- Design note `docs/design/plugins.md` lives only on branch `origin/design/plugins`
  (PR #446, open) - Mimiron's README links to it but it is not on tehuti main.
  Covers: contexts vs plugins, trust/permission prompt (pad A/B), install from a folder,
  per-plugin option sections in contexts, "First plugin: WoW chat router", and a new
  core "virtual pad" component.
- Open issues: #447 virtual pad plugin-set overrides on passthrough (+ powerline status
  method), #448 WoW chat router plugin v1, #106 pure Session protocol module,
  #61 global speech subscription, #62 modal controller capture, #63 plugin overlay and
  status notices, #66 richer phrase mappings, #67 shared speech-text helpers,
  #69 dictation with draft buffer, #444 which add-ons may see keyboard input (deferred),
  #23/#24 JSON cost benchmark / binary encoding.

## 2. Mimiron

- `/home/magnus/Projects/mimiron`: Clojure, built to a GraalVM native binary
  (`build.clj`, `build-native`, CI in `.github/workflows/native.yml` uploads the artifact).
  Locally only REPL and tests (`clojure -M:repl`, `clojure -M:test`).
- Install: copy `mimiron` + `mimiron.json` into `<context-directory>/plugins/`.
- Commits: b2b8009 scaffold; fb1c404 move native-image to Actions;
  49971fa port of the WoW chat router (this is the implementation of tehuti #448).
- Code:
  - `src/mimiron/main.clj` - protocol v0 loop over stdio; handles initialize, focus,
    speech, button; emits `actions` notices. App id hard-coded `#{"wow.exe"}` (a guess).
  - `src/mimiron/router.clj` - pure state machine: sticky channel (say/party/guild/raid/bg),
    each utterance opens chat and types `/p text`; "switch channel" uses D-pad up/down,
    B/Start leave; A sends draft, B cancels; Select pauses dictation; "stop/resume chat".
  - `src/mimiron/bindings.clj` - reads `WTF/Account/*/bindings-cache.wtf` (read-only) to
    press the user's keys for spells/bags/map, else WoW defaults. WTF dir found via
    `~/.local/bin/wow-forever` or `MIMIRON_WTF`.
  - Tests in `test/mimiron/*_test.clj`.
- Pad overrides / powerline channel status are written against #447 (not merged yet).
- `CAPABILITIES.md` is the living needs table; `mimiron.json` the manifest
  (events button/focus/speech, start on_focus, permissions key/text).

## 3. WoW Forever

- Locally: `~/.local/bin/wow-forever` launches `Wow.exe` from
  `~/Games/battlenet/drive_c/World of Warcraft/_forever_` with proton-cachyos wine under
  gamemode. So it is a separate WoW client flavor/install (`_forever_` folder, like
  `_classic_`), running under Wine.
- World of Warcraft Forever, launching midnight tonight (2026-11-03/04, per #447).
  Adds official gamepad support. Runs under CachyOS (proton-cachyos) Wine; Tehuti
  is the compositor that supplies voice and gamepad.

## 4. Gaps (needed from Tehuti, not there yet)

1. Virtual pad overrides + status method (#447): Mimiron depends on it for D-pad
   capture while switching, South/Select overrides, and the powerline label. Unmerged,
   launch is tomorrow.
2. Reliable app identification under Wine: real `app_id` of the WoW window is unknown;
   manifest `app_ids` and `main.clj` guess `wow.exe`. Need either the logged value or
   matching by title/class/exe.
3. Per-plugin dictation hotwords (channel names, "switch channel"): contexts give
   Whisper hotwords, plugins cannot (#66 adjacent).
4. Plugin-originated user feedback ("no key bound"): `notice` action appears in the
   protocol actions list but CAPABILITIES says plugin notices are missing - likely
   core-reserved or unpermissioned; see #63.
5. `speech` to plugins works but is undocumented in the protocol README events section.
6. Plugin options section in a context (e.g. WTF path, channel list) - in design note,
   not in protocol; Mimiron uses an env var instead.
7. Speech routing scope: does Mimiron get speech only while WoW is focused, or globally
   (#61)? Matters for "resume chat" after alt-tab.
8. Draft buffer: Mimiron reimplements drafting; #69 may give a core one.
9. Trust/permission prompt flow not implemented; install is copy-to-folder.

## Voice + gamepad for a Wine game in Tehuti

- Gamepad: a context with `[pad] passthrough = true` gives the app the controller
  through a virtual (uinput) pad; see `~/.config/tehuti/steam_proton/context.toml`.
  Passthrough and plugin overrides are not on tehuti main. They live on branch
  `feat/vpad` (PR #449, "Virtual pad with plugin overrides and powerline status", open,
  mergeable). Without passthrough, Tehuti maps pad buttons to keys/layout (`global/context.toml`).
- Voice: push-to-talk (e.g. `select`+`left_bumper` in steam_proton) runs Whisper;
  phrases come from context `[speech]` tables, and plugins can receive `speech` requests.
  When WoW's native pad support also reads Select, push-to-talk and the game may collide.
- A plugin can, today: get speech/buttons while WoW is focused, then type `/p ...`
  chat lines (`text`) and press bound keys (`key`). With #449 it can also claim
  specific pad inputs ahead of time and set the powerline label.

## Launch-night readiness (midnight 2026-11-04)

Must work:
1. WoW Forever starts via `~/.local/bin/wow-forever` inside Tehuti and gets the pad
   through passthrough, so its native gamepad support works.
2. Tehuti recognises the WoW window: a WoW context must exist and the Mimiron manifest's
   `app_ids` must match.
3. Push-to-talk dictation into chat (`/p text`) and the voice commands for spells, bags and map.
4. Escape hatch: Guide+Start hold for 3 s still releases the controller.

Broken / missing right now:
- No WoW context in `~/.config/tehuti/` (no `[pad] passthrough`, no hotwords, no
  `plugins/` dir with mimiron). Needs creating.
- `app_id` unknown: `wow.exe` is a guess. No WoW entry in Tehuti's logs yet, so do a
  test run before midnight and read the focus log.
- Passthrough + overrides + status (#449) unmerged; the installed tehuti binary must
  be built from `feat/vpad` or main after merge, or D-pad channel switching and the
  powerline label won't work.
- Mimiron binary only built on CI: download the Actions artifact, then copy it in
  with `mimiron.json`.
- Untested end to end: native-image startup against the 2 s initialize deadline,
  and the WTF bindings path under the `_forever_` prefix.
- Degraded fallback if #449 isn't ready: voice-only chat mode (speech then text), no
  pad overrides.

## Open questions for the user

1. Will #447 (and PR #446's design note) land before the 2026-11-04 launch, or should
   Mimiron ship a degraded mode (no D-pad capture, no powerline status)?
2. What is WoW Forever's actual window `app_id` under proton-cachyos wine, and should
   Tehuti match on something sturdier than app_id for Wine games?
3. Should plugin-supplied hotwords, notices and options live in the plugin protocol
   (dynamic) or in the context file (static) - i.e. how much of Mimiron belongs in a
   WoW Forever context vs the plugin?
4. Is the `notice` action meant to be available to plugins (with a permission)?
5. Clojure native binary: any startup-time constraint vs the 2 s initialize deadline
   and `start: on_focus`?
