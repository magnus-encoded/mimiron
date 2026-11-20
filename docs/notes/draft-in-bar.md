# Draft in the power bar

Status: proposal, not implemented. `fair-play.md` and `privacy-audit.md` change only once the wording below is approved.

## Flow

The draft lives in tehuti's power bar, never in WoW's chat box. Voice builds and edits it. A posts it.

- Dictation: record once. The draft takes the previous channel, or `/say` on first use after startup. Switching channel changes the draft's channel.
- Editing: select a word and dictate over it. Only that word is replaced.
- A: the only input that reaches the game. It opens chat, writes `/<channel> <body>` and sends it.
- B: cancels the draft.

## Selection

Right stick, one flick is one step, no repeat while held.

- Flick left: select the previous word.
- Flick right from no selection: select the last word. Flick right again: remove the selection.
- No selection: dictation appends.
- Right-to-left drafts mirror this. Forward is toward the end of the text in reading order, so the end is on the left. Direction is the first strongly directional character, as in the Unicode bidi rule.
- Words are stored in logical order. Only the mapping of flick direction depends on text direction.

## Fair-play rule

One A press posts exactly one chat message, one slash command (`/<channel> <body>`). The unit is the message, not a key count. The message comes from a fixed template, with no loops, timers or retries. Dictation, selection and edits send no game input.

This replaces "1 key, or enter plus 1 text". For tehuti's batch cap it means a "post one message" action with a bounded shape.

## Privacy

Draft text exists only in Mimiron's memory and on the bar. It is never logged. Logs carry error class, method and length only.

## Needs from tehuti

- A plugin method to show draft text in the power bar (#63 overlay and status notices, #447 status method).
- Selection display, and modal pad capture of the right stick while a draft is open (#62). The right stick is the camera in game.
- Plugin `text` must keep Shift, so one string such as `/g Hello! @Bob?` is typed intact.

## Needs from Mimiron

- A word-level draft model: ordered words, a selection index, replace-selected-word, per-channel prefix.
- A single post action on A for one message from the fixed template. Tests: A posts exactly one message and nothing else, and speech alone never produces game input.
- Remove the open-chat-before-every-utterance behavior (ccf9268).

## Open

- Whether the right-stick click (tehuti's fullscreen toggle at column level) conflicts with selection.
- Flick threshold.
