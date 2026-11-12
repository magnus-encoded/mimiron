# Auction mode: voice vocabulary

Written 2026-11-12. Design only: the phrase table is data in `src/mimiron/auction.clj`, which
parses but sends nothing and is not wired into `main.clj` or `router/auction-vocabulary`.
Read with fair-play.md (rules 1, 2 and the game-link exception), game-link.md (situation
bit 2) and playability-gaps.md (row 12, G-fields).

Goal: search, browse, sort, pick a result, set quantity and buy, bid or post with the pad and
voice only, ideally without cursor mode.

## 1. What WoW Forever's auction house gives the pad today

Source: github.com/Gethe/wow-ui-source, branch `forever`, commit 4cd0ab7 "1.60.1 (70888)",
2026-11-10. Our `/mimiron probe` ran on build 70862, so the client is close but not the same
build. **[V]** = read in that source (or our probe). **[A]** = assumed, not seen live.

| # | Claim | Evidence | |
|---|---|---|---|
| 1 | The auction UI is the retail one, `Blizzard_AuctionHouseUI`, load-on-demand, with a `Camelot` data file next to `Shared` and `Mainline`. | `Blizzard_AuctionHouseUI.toc` (`LoadOnDemand: 1`, `[Game]\Blizzard_AuctionData.lua [AllowLoadGameType camelot]`) | [V] |
| 2 | "Camelot" is WoW Forever's game type. The toc's own `AllowLoadGameType` line names only `mainline, cata, mists`; how it loads under Forever isn't clear from the source, but the probe saw `AuctionHouseFrame`. | toc; playability-gaps.md S4 | [A] |
| 3 | No auction-specific gamepad code exists. `Blizzard_AuctionHouseUI` never mentions gamepad or SmartNavigation, and `Blizzard_Gamepad/UI/FrameReforms` only reworks `StackSplitFrame`. The pad drives the house through generic SmartNavigation. | grep of all `Shared/*.lua,xml`; `Blizzard_Gamepad` listing | [V] |
| 4 | SmartNavigation can focus any Button or EditBox, plus frames with mouse-up or mouse-down scripts, and its "click" is MouseDown then MouseUp on the focused frame. So tabs, result rows, column headers, Buy, Bid, Post, Max and the edit boxes are reachable in principle. | `Blizzard_GamepadSmartNavigation/Utility.lua` `SmartNavigation_CanFocusFrame` (l. 263); `SmartNavigation.lua` `PerformClick`, `Click` (l. 1639-1652) | [V] |
| 5 | Whether every control is reached well (scroll lists, dropdowns, tab order) has not been tried. The probe saw `StartFocus`, `FocusJumpHint` and `LockInFocus` on `AuctionHouseFrame` while open, but not on its tabs. | playability-gaps.md S4, R4 | [A] |
| 6 | Tabs: Buy, Sell, Auctions (`BuyTab`, `SellTab`, `AuctionsTab`) are Buttons. | `Blizzard_AuctionHouseFrame.xml` l. 44-66 | [V] |
| 7 | Search bar: `SearchBox` (EditBox, 64 bytes, `autoFocus=false`), `SearchButton`, `FavoritesSearchButton`, `FilterButton` (dropdown), `ClearFiltersButton`. Enter in the box starts the search. | `Blizzard_AuctionHouseSearchBar.xml` l. 4, 21-64; `.lua` `OnEnterPressed` l. 114, `StartSearch` l. 202 | [V] |
| 8 | Sorting is a click on a column header (`AuctionHouseTableHeaderStringMixin:OnClick` → `SetSortOrder`); a second click reverses. Sort orders: Price, Name, Level, Bid, Buyout, TimeRemaining. | `Blizzard_AuctionHouseTableBuilder.lua` l. 886-916; `AuctionHouseEnumsDocumentation.lua` l. 129-134 | [V] |
| 9 | Commodity buying: `QuantityInput` (numeric EditBox, 8 digits, Enter clears focus), `BuyButton`, `BackButton`; then a buy dialog to confirm. | `Blizzard_AuctionHouseCommoditiesBuyFrame.xml` l. 42-82; `SharedTemplates.xml` l. 89-93; `BuyDialog.lua` | [V] |
| 10 | Selling: `QuantityInput` with `MaxButton`, `PriceInput` (a `MoneyInputFrame`, gold and silver edit boxes), `Duration` dropdown, `PostButton`. | `Blizzard_AuctionHouseSellFrame.xml` l. 53-62, 76, 126, 229-259 | [V] |
| 11 | Every number (quantity, price) is typed into an EditBox. There is no stepper. That is the Gap-K in playability-gaps row 12. | items 9, 10 | [V] for the source; R7 (live) still open |
| 12 | `C_AuctionHouse.PlaceBid`, `PostItem`, `PostCommodity` and `CancelAuction` are `HasRestrictions = true`; `ConfirmCommoditiesPurchase`, `SendBrowseQuery` are not. `SendSearchQuery` is capped at 100 calls a minute. | `AuctionHouseDocumentation.lua` l. 60-63, 83-85, 852-900, 1021-1045 | [V] |
| 13 | `HasRestrictions` means a call from add-on code, even from a slash command the player sent, may be blocked or need a fresh hardware event. | standard WoW behaviour, not in the source | [A] |
| 14 | `AUCTION_HOUSE_SHOW` and `AUCTION_HOUSE_CLOSED` exist (they drive situation bit 2). | `AuctionHouseDocumentation.lua` l. 1159, 1237 | [V]; firing live in Forever [A] |
| 15 | With an AH edit box focused, the pad's A types nothing and Enter is a keyboard key. Whether A on a focused box opens anything (an OSK) is unknown. | none | [A], ask the runtime agent with R3 |

What this means: the pad can already browse, sort, pick, switch tabs and press Buy, Bid or
Post through SmartNavigation [V source, A live]. The only hard keyboard need is text and
numbers: the search words, the quantity and the price. Voice is most useful there, and those
are exactly the phrases that need the add-on to write into WoW's UI.

## 2. Phrase table

Rule (fair-play.md rules 1 and 2): one deliberate act gives at most one game input. A spoken
phrase is one act and the A press is another. The "draft" shape below is the existing command
shape (`router/commands`): the utterance presses Enter and types one slash command into chat
without sending it, and A sends it. That is two acts and two inputs, and no new game input.
What then happens inside WoW is the add-on acting on its UI, which is beyond the game link's
"state sync only" exception, so every such row says **NEEDS OWNER RULING**.

"Per press" lists exactly what reaches the game: **U** is the utterance, **A** is the A press.

| Phrase (triggers) | Slot | Mimiron would | Per press, reaching the game | Ruling |
|---|---|---|---|---|
| `auction help`, `what can i say` | none | Show the phrases as a powerline notice | U: nothing | none |
| `leave auction`, `auction off` | none | Leave auction mode for the channel underneath (house stays open) | U: nothing | none |
| `search <words>`, `search for …`, `look up …`, `lookup …` | words, ≤63 chars | Draft `/mimiron ah search <words>` | U: Enter + text. A: Enter. Then the add-on: `SearchBox:SetText`, `StartSearch` | **NEEDS OWNER RULING** (add-on acts) |
| `sort by <column> [reversed]` (price, unit price, name, level, bid, buyout, time, time left) | column | Draft `/mimiron ah sort <column>` | U: Enter + text. A: Enter. Then the add-on: `SetSortOrder` | **NEEDS OWNER RULING** (add-on acts) |
| `pick <n>`, `select <n>` (3, three, third, the third one, number 2, 3rd, top) | position ≥1 | Draft `/mimiron ah pick <n>` | U: Enter + text. A: Enter. Then the add-on selects row n | **NEEDS OWNER RULING** (add-on acts) |
| `quantity <n>` (20, twenty five, a hundred, 1,000) | 1..99999999 | Draft `/mimiron ah quantity <n>` | U: Enter + text. A: Enter. Then the add-on: `InputBox:SetNumber` | **NEEDS OWNER RULING** (add-on acts) |
| `max quantity` | none | Draft `/mimiron ah max` | U: Enter + text. A: Enter. Then the add-on clicks `MaxButton` | **NEEDS OWNER RULING** (add-on acts) |
| `set price <amount>` (12 gold 50 silver; a bare number is gold) | copper > 0 | Draft `/mimiron ah price <copper>` | U: Enter + text. A: Enter. Then the add-on sets `PriceInput` | **NEEDS OWNER RULING** (add-on acts) |
| `listing time <12/24/48> [hours]`, `listing time short/medium/long` | 12, 24 or 48 | Draft `/mimiron ah duration <h>` | U: Enter + text. A: Enter. Then the add-on sets the dropdown | **NEEDS OWNER RULING** (add-on acts) |
| `buy now`, `purchase` | none | Draft `/mimiron ah buy` | U: Enter + text. A: Enter. Then the add-on clicks `BuyButton` | **NEEDS OWNER RULING**; recommend decline |
| `place bid` | none | Draft `/mimiron ah bid` | U: Enter + text. A: Enter. Then the add-on clicks Bid (`PlaceBid`, restricted) | **NEEDS OWNER RULING**; recommend decline |
| `post auction`, `post item` | none | Draft `/mimiron ah post` | U: Enter + text. A: Enter. Then the add-on clicks `PostButton` (`PostItem`/`PostCommodity`, restricted) | **NEEDS OWNER RULING**; recommend decline |
| (browse results, switch tabs) | n/a | No phrase: the D-pad and A already do it, one input per press | Pad only | none |

Why decline buy, bid and post: they spend or list gold, the restricted API (item 12) suggests
Blizzard wants a hardware event on them, and the pad already reaches the button. A voice
"buy" would save one press and add a bot-like path to the most sensitive action in the
house. The money stays on WoW's own button with the player's own A.

A route that skips the add-on, for search, quantity and price (`:alt` in the data): once
the game link carries flag 16, "edit box focused" (drafted in game-link.md, needs tehuti's
`screen_probe`), the player moves to the box with the pad and presses A, and the utterance
types the words or digits as one `text` action into that box, with no chat line. The add-on
only reports focus (state sync). This still needs its own ruling: fair-play.md section 3
wants every dictation to start with the open-chat key, so bare text never fires
keybindings, and here the guard would be the focus flag.

Mode rules, unchanged from game-link.md: in auction mode, dictation types nothing, picking a
channel leaves the mode, and the house closing returns to the channel underneath. Proposed for
the wiring: a drafted phrase never joins an open chat draft; as with commands, it does nothing
while a draft is open.

## 3. What each phrase needs

| Needs | Phrases |
|---|---|
| Mimiron state only (could ship now) | `auction help` (needs tehuti `notice` to show; a status line works today), `leave auction` |
| Mimiron draft + add-on acting (owner ruling, then add-on verbs `/mimiron ah …` in Mimiron.lua) | search, sort, pick, quantity, max, price, duration, buy, bid, post |
| tehuti | `screen_probe` for the game link at all (auction mode only exists while the core offers it); flag 16 plus `screen_probe` for the `:alt` text route; `speech.hints` to prime the triggers (#526) |

Mimiron's own side needs no tehuti change for the drafted shape: Enter, text and the A
override already exist for commands.

## 4. Trigger words against the channel names

Channels in `router.clj`: say, party, guild, raid, battleground, yell, general, reply, plus
whisper. Every trigger is at least two edits from each channel's sound key
(`mimiron.sounds/sound-key`), and `sounds/closest` matches none of them to a channel. The
test `triggers-are-unique-and-sound-unlike-a-channel` checks this.

Rejected because they sit one edit from a channel: `bid` (PT, like raid RT and party PRT),
`post` (PST, party), `price` (PRS, party), `buy` (P, say S), `sell` (SL, say and yell),
`sort` (SRT, party and raid), `amount` (NT, raid), `count` (KNT, guild), `order` (RTR, raid),
`clear` (KLR, guild), `hours` (RS, say and raid). Hence the two-word forms `place bid`,
`post auction`, `set price`, `buy now`, `sort by`.

Kept, with the nearest channel's distance: `search` SRC (2), `look up` LKP (2+), `pick` PK (2),
`select` SLKT (2), `quantity` KWNT (2), `listing time` LSTNKTM (2), `purchase` PRCS (2), `sort by`
SRTP (2), `buy now` PNW (2), `set price` STPRS (3), `place bid` PLSPT (3), `post auction` (4),
`max quantity` (4), `auction help` (3), `leave auction` (3).

Near chat leads, not channels: `pick` is one edit from "check" and `sort by` is near "short".
A switch needs a lead and a connector ("with", "to" …) and then a channel, and "by" is no
connector, so neither starts one. The test `a-trigger-never-starts-a-channel-switch` checks
that.

## Open questions for the owner

1. May the add-on act inside WoW's auction UI on a `/mimiron ah <verb>` the player sent
   (search, sort, pick, quantity, max, price, duration)? It would be a third exception in
   fair-play.md rule 4, beyond state sync.
2. Buy, bid and post by voice: recommend no (above).
3. The `:alt` route: bare text into a box the game link reports focused, without the
   open-chat key.
