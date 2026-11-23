# Game link: Mimiron ⇄ Mimiron add-on

Owner decision 2026-11-11: state sync between Mimiron and its own add-on, never
gameplay automation. Recorded as the second exception in fair-play.md, rule 4.

## Off by default (owner, 2026-11-12)
The shipped add-on draws nothing until the player types `/mimiron link on`, which saves
`MimironDB.link = true`. A fresh SavedVariables means off; `/mimiron link off` turns it
off again, and `/mimiron status` shows the setting. Off means no strip, no `linknames`
and no reload request. The owner's own install keeps it on through that saved setting,
not a code fork. `draw-strip.lua` sets `link = true` before drawing the fixtures.

## Add-on → Mimiron: the strip
`addon/Mimiron/Link.lua` draws 64 cells, each 4×4 physical pixels, from the window's
top-left corner. A cell carries 3 nibbles (R, G, B = nibble × 17), so it tolerates
colour drift of ±8. That gives 96 bytes:
`'M' 0x33 flags session revision situation length payload… checksum`.
Flags: 1 combat, 2 chat box open, 4 wants a reload, 8 busy, 16 voice chat on, 32 voice via
Discord, 64 keep push-to-talk for dictation. Payload: `p=Name,Name`, or `k=KEY;p=Name,Name`
while voice chat is on (`KEY` is WoW's push-to-talk binding; docs/notes/voice-chat-ptt.md).
Situation (version 0x33, 2026-11-12; 0x31/0x32 strips are no longer read): bits 0-1 the group,
0 solo, 1 party (`IsInGroup`), 2 raid (`IsInRaid`), 3 battleground (`IsInInstance` type
`pvp`, which wins over its raid group; arenas count as a party); bit 2 the auction house is
open; bits 3–6 report shown mail, trade, stack-split and merchant windows.
These four bits gate field commands and missing telemetry disables them. The auction bit is set on `AUCTION_HOUSE_SHOW` and cleared on `AUCTION_HOUSE_CLOSED` or a
loading screen, or'd with `AuctionHouseFrame:IsShown()` as a fallback. Both events are in
Blizzard's `AuctionHouseDocumentation.lua` (C_AuctionHouse, github.com/Gethe/wow-ui-source);
`/mimiron probe` shows WoW Forever has `C_AuctionHouse` and the load-on-demand
`AuctionHouseFrame` (S4 in playability-gaps.md). Not yet seen firing live in WoW Forever.

## Modes from the situation (Mimiron's state only)
`router/situation`, applied to each decoded frame in `main.clj` (so only while the core
offers `screen_probe`). It never sends input.
- Group joined or changed: a chosen channel never moves (owner ruling, #12 Q1, 2026-11-14).
  A party kept into a battleground stays party until the player switches by hand, as when
  typing. Only when no channel is chosen yet (chat off, solo or fresh) does joining a party,
  raid or battleground make that channel the default; leaving a group sets nothing. A whisper
  and a switch in progress survive a group change. An open draft keeps its box.
- The first frame seen is only recorded, so a plugin restart or `/mimiron link on` keeps
  the player's pick. A missing strip (loading screen) changes nothing.
- Auction house open: auction mode, powerline "Auction". Dictation types nothing; voice
  actions, command phrases, A and B work as before. Its phrases (`src/mimiron/auction.clj`,
  `docs/notes/auction-voice.md`) draft one `/mimiron ah` line that fills one field
  (fair-play exception 3); voice never buys, bids or posts. Picking a channel leaves the mode; closing the house returns to the
  channel underneath, which a group change never moves.
Decoder: `src/mimiron/link.clj`; cross-checked by `test/fixtures/link-strip.edn`,
which the real Lua writes (regenerate it with a stub-API harness when the format changes).

## Overflow: SavedVariables + /reload
If the names don't fit (88 bytes), the add-on saves them to `MimironDB.linknames`,
draws `p=+` and sets "wants a reload". Mimiron shows "reload soon to sync" on the
powerline, then sends Enter, `/reload`, Enter once it is safe (rules in fair-play.md).
A new session byte means the reload landed, and Mimiron re-reads `Mimiron.lua`
(guild names refresh then too).

## Mimiron → add-on: chat
Plain chat commands, typed only when the strip says the chat box is closed.
Today the only one is `/reload`. New ones go through `/mimiron <verb>` in Mimiron.lua.

## What tehuti must add (drafted, not built; tehuti owns it)
- Plugin → core notice `screen_probe.watch {x, y, step, count}`. The core samples
  `count` pixels at `(x + i·step, y)` in the focused window's surface coordinates.
  Only for windows matching the plugin's app_ids, and only while focused.
- Core → plugin notice `screen_probe {cells: [[r,g,b], …]}` when the cells change,
  plus at least once per second while focused. Mimiron's warn-then-reload timing
  needs that heartbeat. A sampling rate of about 4 Hz is enough.
- Permission name for the manifest (#444 vocabulary): suggest `screen_probe`, bounded
  to one row of at most 64 points. Audit A12 said to keep "screen" permissions off
  the vocabulary; this narrow form is the owner's exception.
- Not added to `mimiron.json` yet: a strict core could reject an unknown permission.
- Mimiron's side is done and waits on the core: `main.clj` sends `screen_probe.watch`, and
  reads `screen_probe`, only when initialize offers `options.screen_probe`. `speech.hints`
  waits in `live-features` (empty). A strict core logs and drops unknown methods and
  counts them toward a plugin restart. The contract for seshat:
  `docs/notes/screen-probe-contract.md`.

## Seshat's answer (2026-11-11, tehuti #626)
- Yes, as a sensitive manifest permission `screen_probe`, under tehuti ADR 0009 (PR #627):
  the user grants it for one named application, through a question tehuti asks.
- The bounds go in the manifest. The cap: at most 64 points in one row, inside the
  top-left 256×16 of the window. Our watch fits: x 2..254, y 2.
- Sampled in window buffer pixels, only while focused. The heartbeat (1/s) and on-change
  delivery are accepted, at about 4 Hz.
- Blocked on tehuti: recorder fix #612, then the grant question, then this. No date.
- Don't list it in the manifest or initialize events until seshat says it's live.
- `speech.hints` is noted for #526 but not wired in the core yet.
- Open for us: the manifest needs fixed app_ids, and `steam_proton` covers every Proton
  game. Raise it with seshat when the grant question is designed.

## Tiled window (screenshot 2026-11-11 22:59)
- The strip starts at the WoW window's own top-left: screen (864, 16) inside the tile gap.
  Cells are still crisp 4×4, so it's at (0, 0) in buffer coordinates in both tiled and
  fullscreen mode. The core must sample buffer-relative, never screen-relative.
- Unfocused, the composited pixels were dimmed to about 0.67 per channel. `decode`
  falls back to rescaling from the anchor cell 0, which recovers from a uniform dim but
  not from an offset or a scaling error. Sent to seshat as an addendum to #626.
