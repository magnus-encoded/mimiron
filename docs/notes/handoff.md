# Mimiron handoff (tehuti-wow-forever-plugin → mimiron-7e)

Written 2026-11-03. Code ownership moves after launch night.

## Origin and rationale

- Owner interview, recorded in tehuti `docs/design/plugins.md` (PR #446).
  Plugins are super experimental. Contexts are static config; plugins are
  dynamic programs. Community first, any language, closed source allowed.
- First plugin is the WoW Forever chat router (tehuti #448, moving here). It's
  needed because WoW can't be played without a keyboard otherwise. It's a
  plugin rather than a context because channel awareness shows on the powerline.
- The chat mode works like a vim mode: the channel is sticky until switched.
  Gameplay stays on the game's own gamepad support.
- Virtual pad: the owner ruled it a core component a context opts into, plus a
  protocol clarification, not a lock-in and not an ADR. The core applies
  overrides that plugins set ahead of time (ADR 0003). Protocol is in tehuti
  #447 / feat/vpad, docs commit ca8d96c29.
- Name: Mimiron, the titan tinkerer, matching Tehuti's divine naming.
- Language: Clojure (owner: compiled, a little obscure, people like it).
  Only a REPL runs locally; GraalVM native-image runs on GitHub Actions. The
  repo is public for free CI.
- Behaviour is ported from Seshat's Python prototype (tehuti worktree
  `wowchat`, 4b0daf5bc). The behaviour was ported, not the code.

## Code map

- `src/mimiron/router.clj`: pure state machine. `speech`, `button` (with `via`
  :pad or :request), `focus`, `status`, `overrides`.
- `src/mimiron/bindings.clj`: bindings-cache.wtf reader, read only.
- `src/mimiron/main.clj`: the wire. `sync!` sends `pad_overrides`/`status`
  only when they change. `app-ids` lives here.
- `test/`: 25 tests. `CAPABILITIES.md`: what Tehuti still lacks.

## Rejected

- An ADR for the virtual pad: the owner said it's an addition, not a lock-in.
- Graphical channel overlay in v1. D-pad stepping on the powerline is used instead.
- Python (prototype only), Rust (proves nothing about "any language"), Nim/OCaml.
- native-image locally. CI only, by owner decision.
- Discord: deferred until after the 2026-11-04 launch build. Revisit then: how
  Discord and game chat share the mic.
- Voice rebinding via a companion WoW add-on, Wowhead lookups, Wine/add-on
  management, dungeon-end channel offer: all later.

## Open owner actions

- War Room owner action 2: transfer tehuti #448 → magnus-encoded/mimiron.
- Real WoW app_id: `wow.exe` is a guess, used in `main.clj` app-ids and
  `mimiron.json` app_ids (a test keeps them equal). Seshat sends the value.
- Permission vocabulary in the manifest/protocol (tehuti #444, design note
  "open" list): owner decision, not ours.

## Launch-night risks

- Wrong app_id: nothing routes and no status shows. Check focus logs first.
- Select is taken from the game whenever a channel is on (pause toggle). If
  WoW's gamepad UI needs Select, move pause to a held chord or voice.
- Dictation sends Enter and the text in one batch. WoW's chat box may not be
  open when the text arrives, and text under Wine may fall back to key taps
  (watch `/` and layout). If text is lost, split into two submissions.
- Speech goes to the first matching speech plugin. Without per-plugin
  hotwords, Whisper may mangle channel words. The mishearing map in
  router.clj and the sound match after a chat-like trigger cover some of it;
  priming covers most (docs/notes/mode-switch-speech.md).
- The native binary has only been smoke tested (initialize). It's untested
  inside the real core. Reflection warnings are on, though.
- Non-virtual contexts: South presses never reach plugins (the core sends
  Enter). The :request path relies on the release ending the draft.
- Launcher-path parsing is a regex over `~/.local/bin/wow-forever`.
  `MIMIRON_WTF` overrides it.

## Next

1. Set the app_id, then run e2e with the virtual context. Fix what breaks.
2. Per-plugin hotwords for channel names: Mimiron's side is done and gated on
   `options.speech_hints`; waits on tehuti #526 and seshat
   (docs/notes/seshat-wow-speech-hotwords.toml).
3. Plugin notices for feedback ("no key bound").
4. Discord coexistence after launch; then a controller-picked channel list.
5. Companion add-on (Lua) for voice rebinding.
