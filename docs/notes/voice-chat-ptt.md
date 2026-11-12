# Voice chat push-to-talk

Owner request (2026-11-12): while WoW Forever voice chat is on, tehuti's push-to-talk
button (Share/Record on the pad) is WoW's voice chat key. A setting keeps the button for
dictation. Voice chat runs through Blizzard's voice proxy or through the Discord
integration.

Marks: **[V]** is verified against a primary source (named). **[A]** is assumed.

## Research

### What the add-on can read
Source: Blizzard's generated API docs in the retail UI mirror Gethe/wow-ui-source,
branch `live`, commit 297d7aaa, `Interface/AddOns/Blizzard_APIDocumentationGenerated/VoiceChatDocumentation.lua`.
They are verified for retail. For WoW Forever (build 1.60.1, WOW_PROJECT_ID 18, toc 16001,
from the saved probe) [V], the same API is **[A]** until `/mimiron probe` reports it.

- `C_VoiceChat.GetActiveChannelID()` returns a nilable channel ID; `GetActiveChannelType()` [V].
- `C_VoiceChat.GetCommunicationMode()` returns `Enum.CommunicationMode`: PushToTalk = 0,
  OpenMic = 1 [V].
- `C_VoiceChat.GetPushToTalkBinding()` returns a table of key strings, such as
  `{"LSHIFT", "V"}` [V].
- `GetPTTButtonPressedState()`, `IsLoggedIn()`, `IsEnabled()` [V].
- `GetChannel(id)` returns `VoiceChatChannel` (isActive, isTransmitting, members with
  isSpeaking and energy) [V]. Mimiron reads none of the channel or member fields.
- Events [V]: `VOICE_CHAT_CHANNEL_ACTIVATED`, `_DEACTIVATED`, `_REMOVED`, `_JOINED`,
  `VOICE_CHAT_COMMUNICATION_MODE_CHANGED`, `VOICE_CHAT_CHANNEL_TRANSMIT_CHANGED(channelID,
  isTransmitting)`, `VOICE_CHAT_PTT_BUTTON_PRESSED_STATE_CHANGED(isPressed)`,
  `VOICE_CHAT_CHANNEL_PTT_CHANGED`, `VOICE_CHAT_LOGIN`, `VOICE_CHAT_LOGOUT`, plus member
  active and speaking events. `VOICE_CHAT_CHANNEL_DISPLAY_NAME_CHANGED` is marked
  `SecretInChatMessagingLockdown`; Mimiron reads nothing of it.
- The PTT key is a custom binding, registered through
  `CustomBindingManager:AddSystem(Enum.CustomBindingType.VoicePushToTalk, C_VoiceChat.GetPushToTalkBinding, …)`
  [V, retail mirror]. It isn't in `bindings-cache.wtf` [V, local grep, and that file is
  empty, playability-gaps row 28]. So only the add-on can report the key.

### Discord
- Retail `C_Discord` (`DiscordDocumentation.lua`) covers OAuth, guild linking and server
  lists. It has no voice functions [V].
- Forever's `Config.wtf` has `SET voiceProvider "1"` and `SET voiceUseDiscordSettings "1"`
  [V]. Neither CVar is in the retail mirror [V, GitHub code search]. Reading 1 as
  "Discord" is **[A]**. `/mimiron probe` now prints both CVars so the owner can compare
  them with the in-game setting.
- The Discord **desktop app** is outside the game. The add-on can't see it. Discord
  publishes nothing on supporting the xdg-desktop-portal GlobalShortcuts portal **[A]**.
  Users report its PTT works only while an XWayland window has focus, and a compositor
  "pass key" rule is the usual workaround **[A]**: CachyOS forum, Hyprland discussion
  #10351, Discord support community thread 4405001308823. tehuti has no portal or
  GlobalShortcuts code [V, `git grep` on origin/main].

### tehuti push-to-talk today
Verified on tehuti origin/main 062fbb002, read only.
- The WoW context, `~/.config/tehuti/steam_proton/context.toml`, has `[pad]
  passthrough = true, virtual = true, push_to_talk = ["record"]` [V].
- `passthrough_controller` and `passthrough_talk_held` in
  `crates/core/src/dispatch/mod.rs` start and stop speech (`SpeechInput::Press` and
  `Release`) while the chord is held [V].
- `crates/core/src/vpad.rs` `Filter::step`: "Buttons in the focused context's
  push_to_talk chord are never consumed." So **pad overrides can't take PTT over** [V].
- The virtual pad's key list (`controller.rs` ~494-504) has no `KEY_RECORD`, so Record
  never reaches WoW [V].
- `Action::KeyDown` and `KeyUp` are reserved for the core (protocol `lib.rs` 1203-1206,
  core `plugin.rs` 149-164). **A plugin can't hold a key** [V].
- Context `hold = true` mappings exist (`hold_key` in core `lib.rs`), but a held key
  takes no modifiers, hold mappings skip PTT buttons, and a passthrough context releases
  them early (`docs/protocol/README.md` ~277) [V].

Conclusion: the core needs one new piece, a **routed hold**. A plugin says where PTT
goes, and the core holds the key for exactly as long as the player holds the button.

## Flow

1. The add-on draws voice state in the game-link strip (below).
2. Mimiron decodes it and works out a route: `speech` (dictation, today's behaviour) or
   `key` (WoW's PTT key).
3. When the route changes, Mimiron sends `push_to_talk.route` to the core.
4. The player holds Share. Under a `key` route the core presses the key, plus any
   modifiers, and releases it when the button comes up. No speech session starts.

The route is `key` only when all of these hold:
- WoW is focused;
- the core offers both `screen_probe` and `push_to_talk.route`;
- the strip says voice chat is on (an active channel in push-to-talk mode; open mic
  needs no key, so the button stays on dictation);
- the player hasn't chosen dictation;
- the chat box is closed and no Mimiron draft or channel switch is open (a held V would
  type into the box);
- the key is one tehuti can press: letters, digits, F1-F12 and named keys, with Ctrl,
  Alt or Shift. A mouse button can't be pressed, so PTT stays on dictation and the
  powerline says "PTT: dictation (voice chat key not usable)".

The strip is sampled at about 4 Hz, so a route change lags by up to about 250 ms.

## The setting
`/mimiron ptt voice` (default) or `/mimiron ptt dictation`, saved as `MimironDB.ptt`.
Dictation is drawn as flag 64. Voice phrases draft it, sent only with A:
"push to talk voice", "ptt voice", "push to talk dictation", "ptt dictation".
`/mimiron status` shows the setting. Mimiron's powerline adds "PTT: voice chat (Discord)",
"PTT: voice chat" or "PTT: dictation" while voice chat is on.

## Strip format additions
- Flags: 16 voice chat on (an active channel in PTT mode), 32 via Discord
  (`voiceProvider` is "1"), 64 keep PTT for dictation.
- Payload: `k=KEY;p=Name,Name`, where `KEY` is the binding joined by `-` with
  left and right modifiers folded (`LSHIFT` becomes `SHIFT`), for example `k=SHIFT-V`.
  `k=` is present only while voice chat is on. It never holds `;` or `,`.
- Old decoders see an unknown prefix; the new one still reads `p=…` alone. Fixtures
  `test/fixtures/link-strip*.edn` are drawn by the real Lua; `link-strip-voice.edn`
  covers the new fields.

## Mimiron side (built, gated)
Files: `addon/Mimiron/Link.lua`, `addon/Mimiron/Mimiron.lua`, `src/mimiron/link.clj`,
`src/mimiron/main.clj`, `src/mimiron/router.clj`. Tests: `test/mimiron/voice_ptt_test.clj`
(a fake core), `link_test.clj`, `router_test.clj`.

Nothing changes until initialize advertises `options.push_to_talk_route`. Without it
Mimiron sends no route and shows no PTT status.

## tehuti side (drafted; seshat owns tehuti and its config)

```json
// core -> plugin, initialize
{"options": {"screen_probe": "screen_probe.watch", "push_to_talk_route": true}}

// plugin -> core notice
{"jsonrpc": "2.0", "method": "push_to_talk.route", "params": {"to": "key", "key": "v", "mods": ["shift"]}}
{"jsonrpc": "2.0", "method": "push_to_talk.route", "params": {"to": "speech"}}
```

Contract:
- A route applies only while one of the plugin's app_ids is focused. It falls back to
  `speech` on focus loss, plugin exit or restart. Every session starts on `speech`.
- On the PTT chord press under a `key` route: KeyDown for the mods, then the key. On the
  first chord release: KeyUp in reverse order. No speech session runs.
- A route change during a hold doesn't touch that hold. It applies to the next press.
- On focus loss mid-hold, the core releases the keys at once.
- `key` uses the same names as the `key` action. Unknown keys are refused and logged
  without content.
- Manifest permission: suggest `push_to_talk_route`, in the #444 vocabulary.
- The name `push_to_talk_route` is a suggestion for seshat to confirm.

Discord desktop app (not the in-game integration): out of scope here. It needs either a
GlobalShortcuts portal backend in tehuti or the core delivering the hold to an unfocused
Discord window. That's an owner decision.

## Privacy
Voice state is state. The strip carries three bits and the player's own PTT key name.
It never carries audio, channel names, member names, who is speaking, or anything said.
The voice probes in `/mimiron probe` print presence, booleans, the mode, the binding and
two CVars only. Routes and the status hold no content. No logging was added.

## Fair play
One held press is one held input: the key goes down when the player presses the button
and comes up when they release it. Nothing repeats, toggles, latches or times out by
itself. This is fair-play rule 3, and it equals the player holding the key on a keyboard.
Mimiron never presses the PTT key itself; it only tells the core where the button goes.

## Owner decisions
1. Default: voice (as built) or dictation.
2. Setting location: the add-on's SavedVariable (as built), a tehuti context option, or both.
3. Open mic keeps the button on dictation (as built). Should it?
4. Confirm `voiceProvider = 1` means Discord: run `/mimiron probe` with each provider.
5. The route needs the game link, which is off by default (`/mimiron link on`).
6. Discord desktop app support under Wayland: portal backend or core-delivered hold.
