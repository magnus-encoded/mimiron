# Router input audit

2026-11-04. Scope: router.clj, including keys resolved through bindings.clj.

- Enter is emitted only for a virtual-pad A press with a known draft.
  Speech bindings resolving to Enter (including modified Enter) are suppressed.
  The non-virtual request path delegates A to the core.
- Escape is emitted only for B with a known draft, outside channel switching.
  Speech bindings resolving to Escape (including modified Escape) are suppressed.
- Voice stop/channel changes no longer press Escape. They preserve draft tracking,
  allowing the player to send or cancel explicitly. A newly selected channel
  applies to the next draft; further utterances append to the existing line.
- First dictation uses OPENCHATSLASH and a channel command without its slash.
  If the binding is unavailable or unsafe, no text is emitted and no draft is
  claimed. Every subsequent utterance also starts with OPENCHATSLASH before
  appending text, and emits nothing if that binding is unavailable or unsafe.

## Remaining limitations

Mimiron receives no chat-box state or physical keyboard events. It cannot tell
whether a player opened a box manually, closed a tracked draft, or replaced it
with another box. Reading the game to discover this is outside the project rules.

- First dictation into a manually opened box adds the open-chat key and channel
  command to its existing contents. It does not submit them. The player must
  review the resulting line before A.
- If the player or game closes a tracked box, the next utterance opens chat
  before typing, keeping its letters out of gameplay. In an already open box,
  the open-chat key adds a visible "/" before the extension. The player reviews
  this before A; that cost is preferable to letters firing abilities. A
  replacement box can still receive the text. Focus retains tracking but does
  not establish ownership.
- Non-chat voice commands still press the player's bindings when no draft is
  tracked. Those keys may insert characters or edit a manually opened box.
  Suppressing all such commands would remove the voice gameplay feature; no
  reliable ownership signal is available to gate them.
- A/B on a tracked draft may send/cancel a replacement manual box. Both require
  the corresponding deliberate player press, but tracking cannot prove ownership.
- WoW delivery, keyboard layout, and text injection behavior require in-game
  verification; unit tests establish emitted actions, not client behavior.

Tests explore all reachable router states for the Enter invariant and exercise
modified Enter/Escape bindings. No game state or message content is logged.
