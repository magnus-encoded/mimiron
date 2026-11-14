# Fair play: Mimiron and Tehuti against Blizzard's rules

Written 2026-11-03. Code read: mimiron `main` (b4f3af9), tehuti `feat/vpad` (3bdd4dd78).
Policy: do nothing that rubs Blizzard the wrong way. Look nothing like a bot.

## 1. What Blizzard says (primary sources)

Blizzard EULA, https://www.blizzard.com/en-us/legal/fba4d00f-c7e4-4883-b8b9-1b4500a402ea/blizzard-end-user-license-agreement
- 1.C.ii.1 bans "cheats; i.e. methods not expressly authorized by Blizzard".
- 1.C.ii.2 bans "bots; i.e. any code and/or software, not expressly authorized by
  Blizzard, that allows the automated control of a Game".
- 1.C.ii.3 bans hacks, meaning accessing or modifying the software without authorization.
- 1.C.ii.4 bans "any code and/or software, not expressly authorized by Blizzard, that
  can be used in connection with the Platform". Read literally, this covers Mimiron
  and Tehuti, along with every controller mapper and Steam Input.
- 1.C.vi bans software that "intercepts, collects, reads, or 'mines' information".
- 1.C.viii bans intercepting, emulating or redirecting Blizzard's communication protocols.
- 1.C.ix bans "third-party programs or tools not expressly authorized by Blizzard".

Official WoW forum posts by Blizzard staff:
- Kaivax, 2025-08-05, https://us.forums.blizzard.com/en/wow/t/prohibitions-on-third-party-software/2142972 :
  software that "modifies the World of Warcraft game client" is against the ToS.
  Players must remove software "that bypasses the security of the game client".
- Input broadcasting, 2021-05, https://us.forums.blizzard.com/en/wow/t/policy-update-for-input-broadcasting-may-2021/956610/1
  and https://news.blizzard.com/en-us/article/23558957/policy-update-for-input-broadcasting-software :
  bans "all software and hardware mechanisms to mirror commands to multiple World of
  Warcraft accounts" and anything that would "automate or streamline multi-boxing in any way".

Could not verify:
- **"One hardware event = one action."** I found no Blizzard EULA, ToS or support page
  that states it. The wording comes from player posts, for example
  https://us.forums.blizzard.com/en/wow/t/blizzard-banning-all-software-that-emulates-a-key-input/956893?page=2
  and https://eu.forums.blizzard.com/en/wow/t/keyboard-mashing-through-keyboard-software/367927 .
  The in-game rule that protected actions need a hardware event is enforced by the
  client's Lua API, and it is documented only on community wikis. Even so, we treat
  the 1:1 rule as binding.
- **Accessibility tools, controller mappers and voice tools.** I found no official
  Blizzard statement that allows or bans them. Support staff reportedly point people
  to the EULA. ConsolePort's claim ("not prohibited as long as it doesn't automate")
  is the add-on's own wording, not Blizzard's.
- Whether WoW Forever has separate terms beyond the Blizzard EULA: not checked.

What this means: nothing third-party is "expressly authorized", so there is no safe
harbour. Blizzard enforces against automation, multiboxing, client modification,
memory or network reading, and multi-action macros. Our defence is to stay a plain
input device: one human act gives one keybinding, the same as a keyboard.

## 2. Fair-play principles (Mimiron and every Tehuti plugin)

1. **Causality.** Every game input traces back to one deliberate human act: one button
   press, or one spoken command or utterance. Nothing reaches the game without one.
2. **1:1.** One act gives at most what one keybinding press does. The only exception is
   dictated chat: the user's own words, typed verbatim, in the chat box they opened.
3. **No loops, timers, repeats, holds, delays or sequences.** No turbo, no auto-repeat,
   no rotation, no "press X then Y". Holding a key is the core's job, mirrored 1:1 from
   a held button.
4. **No reading the game.** No memory, network, screen pixels, OCR, combat log, chat log
   or add-on SavedVariables. Focus (app_id and title) comes from the compositor only.
   **Sole exception (decided by the owner, 2026-11-09):** guild member names, from
   Mimiron's own add-on SavedVariables, only while the player has turned
   `/mimiron guildnames on` (default off). Local, in memory, never logged, no message
   content, refreshed only on /reload or logout. Nothing else is read from SavedVariables.
   **Second exception (owner, 2026-11-11): the game link** (`docs/notes/game-link.md`).
   Mimiron and its own add-on sync state: the add-on draws a pixel strip (party names,
   combat/chat/busy flags) that tehuti samples, and party names that overflow it go to
   the add-on's SavedVariables. Owner's ruling: this is state sync between Mimiron and its
   add-on, never gameplay automation, and neither the ToS nor its spirit is broken. Only
   the add-on's strip is read, no other pixels. The strip is off by default (owner,
   2026-11-12); `/mimiron link on` shows it and `/mimiron link off` hides it again.
   The one unprompted input is `/reload` (Enter, text, Enter), sent only when the add-on
   asks, after a 5 s powerline warning, out of combat, with the chat box closed, with no
   cast or shop window and no draft, at most once per 10 minutes (`src/mimiron/link.clj`).
   **Third exception (owner, 2026-11-14): voice fills a WoW text field.** One spoken phrase
   may fill one field of any focused WoW text box, such as the auction house's search,
   quantity, price, sort, pick and listing time. It never sends, accepts, buys, bids or
   posts: those stay on the player's own button press. Limits: the phrase fills one field
   and nothing else. Where Mimiron's add-on does the fill, the phrase drafts one
   `/mimiron …` line that only the player's A sends, and B cancels it. The one compound
   step is that a search phrase also runs that search, since a search box is only filled
   to be searched. A sort phrase makes at most one sort query. The add-on's feedback names
   the field, never its content, and neither side logs what was filled. The add-on never
   calls a buy, bid, post or confirm API. Auction house: `src/mimiron/auction.clj` and
   `addon/Mimiron/Auction.lua` (#6). Issue #20 generalises the fill path to other boxes.
5. **Only the user's bindings.** We press keys the user bound in WoW. We never write
   WoW files, change bindings or inject macros. We never touch the client or its files.
6. **One account, one window.** No broadcasting to other clients and no multibox help.
7. **Attended only.** Input stops when WoW loses focus. Nothing runs while away.
   Dictation is visible on screen (powerline status) and can be cancelled before it is sent.
8. **Content is the human's.** Chat text is what the user said, never generated, padded,
   translated or sent on a schedule. No spam or advertising.

## 3. Audit

Status: OK means the code holds the principle, GAP means it does not, RISK is a judgement call.

| # | Where | Finding | Principle | Owner |
|---|---|---|---|---|
| A1 | tehuti `crates/compositor/src/plugins.rs:396-399`, `:321-333` | GAP. A plugin can send unsolicited `actions` notices at any time, with no triggering event. They are checked only for permission (`crates/core/src/plugin.rs:145-166`). So a plugin could run a timer loop that presses keys, which is a bot. Mimiron does not do this, but the API allows it. | 1, 3 | tehuti |
| A2 | tehuti `plugins.rs:27-28`, `:102-111`; `core/src/plugin.rs:145` | GAP. There is no limit on the number of actions per batch or per second. The only limit is the stdout byte flood (256 KiB/s). One event can carry an unbounded key list. | 2, 3 | tehuti |
| A3 | mimiron `src/mimiron/bindings.clj:69-78` | RISK. It reads `WTF/Account/*/bindings-cache.wtf`, a file the game writes. It is read only and contains the user's own config, not game state. Still, EULA 1.C.vi ("reads ... information") is the clause most likely to be cited against it. | 4, 5 | mimiron |
| A4 | mimiron `src/mimiron/router.clj:243-245` | RISK. One utterance becomes `enter` plus `text` in one batch: two inputs, which is the documented exception (P2). While chat mode is on, every utterance is sent. Room talk could be posted without a deliberate act. A draft review step before sending would close this. | 1, 7, 8 | mimiron |
| A5 | mimiron `router.clj:242`, `bindings.clj:46-52`, `:6-9` | OK. A voice command presses exactly one key, which the user bound. It falls back to WoW's own default key only when that key is not rebound. Logging "no key bound" (handoff Next 3) would help. | 2, 5 | mimiron |
| A6 | mimiron `router.clj:263-264`; `main.clj:114-115`, `:134` | OK. Pad South gives Enter and East gives Escape, one each per press. `pad_input` replies through the notice path (`main.clj:134`) only in response to a pad press, so it depends on A1 never being abused. | 1, 2 | mimiron |
| A7 | mimiron `main.clj:90-94`, `:131`, `:139-144`; `mimiron.json` | OK. It is inert unless the focused window is steam_proton titled "World of Warcraft". The `app_ids` value is broad (any Proton game) and is guarded by the title check. | 7 | mimiron |
| A8 | mimiron, whole repo | OK. There is no network access, screen capture, memory reading, add-on or file writing. There are no timers or threads (`main.clj:161-181` is a pure reduce over input lines). | 3, 4 | mimiron |
| A9 | tehuti `crates/protocol/src/lib.rs:969-1000`, `core/src/plugin.rs:149-150` | OK. `KeyDown`/`KeyUp` are reserved for the core, so plugins cannot hold keys. | 3 | tehuti |
| A10 | tehuti `plugins.rs:385-394` | Unverified. `submit_actions` is delivered whether or not its `event_id` is still pending. A plugin may be able to submit twice for one event, or long after it. Check how core `step` drops late or duplicate submissions. | 1, 2 | tehuti |
| A11 | tehuti, speech pipeline | Unverified. Is the mic always on, or push-to-talk? Always-on speech plus sticky chat (A4) is how unattended posts could happen. | 7 | tehuti |
| A12 | tehuti `protocol/src/plugin.rs:34-38` | RISK. `Quit` and future permissions are fine. Any future "pointer", "screen" or "read window" permission would break principle 4 for the game. Keep it off the vocabulary (tehuti #444). | 4 | tehuti |

What tehuti's plugin API could enforce for every plugin, so policy does not depend on trusting each plugin:
- **Causal tokens.** Every input action must carry the `event_id` of a live human event,
  so drop the notice path (A1) or reduce it to notices only. Accept each event_id once,
  and only within its budget (`BUTTON_BUDGET` 100 ms, `SPEECH_BUDGET` 2 s).
- **1:1 cap.** A button event allows at most 1 `key` action. A speech event allows at
  most 1 `key`, or **open-chat key + one text** as a single action group. The
  group types the player's dictation into chat and never submits it.
  Every dictation, including an extension, needs the open-chat key because the
  player or game may have closed a tracked box: bare text could fire gameplay
  bindings. In an already open box this adds a visible "/" for the player to
  review before pressing A. Anything more is rejected and counted as invalid.
- **Rate ceiling.** Input actions per plugin may not exceed the human events delivered
  to it. Add an absolute cap as well, for example 10 per second, and log any breach.
- **Focus gating.** Deliver a plugin's input actions only while one of its `app_ids` has
  focus. Drop them on focus change.
- **No hold or repeat primitives** for plugins: keep `KeyDown`/`KeyUp` core-only, and
  never add delays or repeat counts to `Action`.
- **Manifest declaration.** Add a `game_input: true` flag that triggers the rules above
  and a "fair play" line in the plugin listing.
- **Audit log.** Record counts only (event to action), never content (see privacy-audit.md).

## 4. Draft letter to Blizzard

> Subject: Accessibility tool for playing WoW on Linux with a controller and voice
>
> Hello,
>
> We make Tehuti, an open-source Linux desktop for using a PC from the couch with a
> game controller and voice, in the spirit of Steam Big Picture. Mimiron is a small
> open-source Tehuti plugin for World of Warcraft. WoW's own gamepad support covers
> play, but chat still needs a keyboard. Mimiron lets a player dictate a chat message
> to a channel they choose, and open the game's panels (spellbook, bags, map, quest
> log, talents and the like) by voice.
>
> What it does: when the player speaks or presses a button, it sends at most one key
> press from the player's own WoW key bindings. For dictated chat, it opens the chat
> box and types the player's words exactly as spoken, and the player sends or cancels
> them with a button. It reads the key bindings file WoW keeps in the WTF folder, read
> only, so that it presses the keys the player chose.
>
> What it does not do: it does not modify or inject into the client, read game memory,
> network traffic or the screen, or run add-ons or macros. It has no timers, repeats or
> sequences, and does nothing without a human press or utterance. It never acts when
> WoW is not focused, and it works with one account only.
>
> The source is public at [repo URL]. We would rather ask than assume. Is this use
> acceptable, and is there anything you would like us to change or not do? We are happy
> to adjust.
>
> Thank you, Magnus Vikan, [contact]

Before sending, the letter is only true once A4 has a send step that everyone agrees on.
That is already true for the pad path, `router.clj:264`. Also check what happens with
non-virtual contexts. The "never acts unfocused" claim depends on A1, so fix A1 or
soften that sentence.
