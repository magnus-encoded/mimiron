# Playability gaps: controller and voice, no keyboard

Written 2026-11-12. Read only: no game driven, no code changed.
Goal: every player activity in WoW Forever works with the pad and voice (tehuti OSK
allowed on rare screens, GLOSSARY "Keyboard-free"), ideally without cursor mode.

## Legend

- **WoW**: covered by WoW Forever's own gamepad support. **Mim**: covered by Mimiron
  (plus tehuti voice/OSK). **Gap-K**: forces a keyboard (physical, or tehuti's OSK as
  the only fallback). **Gap-C**: works only in cursor mode (pad-driven mouse).
- **[V]** verified from a cited source. **[A]** assumed, inferred, not checked live.
  Questions that live evidence would settle are listed for the runtime diagnosis agent
  (`~/Games/battlenet/AGENTS.md`) in "Questions for the runtime agent".

## Sources

- **S1** Blizzard, "Explore WoW: Forever with a Gamepad" (3 Nov 2026),
  https://worldofwarcraft.blizzard.com/news/24316974/ : left stick moves, LB/RB target
  friendly/hostile, LT/RT/both page four bars, LB+RB+D-pad switches three bar sets
  (84 slots), LB+RB+B/Up/Down/Y opens Backpack/Quest Tracker/Chat/Buffs, Menu opens
  the main menu, View changes the focus frame, Options > Gameplay > Gamepad. Bags and
  menus: "interface updates are ongoing"; "typing in chat still requires a keyboard";
  a keyboard-free experience is a "longer-term aim". Labelled beta/alpha.
- **S2** Press relaying Blizzard (frvr.com, beebom.com, warcrafttavern.com beta notes
  Oct 1/8/16): "all major gameplay and core user interface experiences ... movement,
  spells, interactions, UI navigation, etc."; "still missing functionality in some
  areas"; class flyouts, compact action bar, static gamepad UI bindings, raid/party
  frames, Auto Attack setting. Secondary sources.
- **S3** Retail 9.0.1 gamepad guide (player post on Blizzard forums),
  https://us.forums.blizzard.com/en/wow/t/guide-to-the-new-gamepadcontroller-support-in-901/683913
  and warcraft.wiki.gg (`GamePadEnable` default 0, `GamePadCursorLeftClick` default
  PADRTRIGGER, `GamePadEmulateShift/Ctrl/Alt/Esc`, `GamePadCursorCentering`). That mode
  was cursor based: quest log, bags, loot, NPCs, ground targeting needed the cursor.
  WoW Forever replaces much of it (S1, S4), so S3 is only a fallback picture.
- **S4** Mimiron's own `/mimiron probe` output, `WTF/Account/*/SavedVariables/Mimiron.lua`
  (build 1.60.1.70862, toc 16001, WOW_PROJECT_ID 18, runs 2026-11-07 and 11-09):
  `C_GamePad.IsEnabled = true`, plus 1229 global names containing "gamepad". This proves
  that a symbol **exists**, not that the screen behaves well. Relevant names:
  `C_GamepadUI`, `C_GamepadTargeting`, `GamepadActionBar*` incl. `GamepadActionBarEditFrame`
  and `CONTEXT_ACTION_LABEL_BIND_TO_GAMEPAD_ACTION_BAR`, `GamepadSpellFlyoutMixin`,
  `GamepadRadialContextMenuMixin`, `GamepadReticleMixin`, `GamepadBagBarMixin`,
  `GamepadBackpackButtonMixin`, `GamepadItemPickupCursorMixin`, `GamepadKeyRingMixin`,
  `GamepadGroupLootRollFrameMixin`, `GamepadCinematicSkipButton`,
  `MerchantFrame_SetupGamepad`, `QuestFrame_SetupGamepad`, `RolePollPopup_SetupGamepad`,
  `GuildInviteFrame_SetupGamepad`, `CompactRaidFrameManager_SetupGamepad`,
  `SendMailScrollFrameGamepadFocusAreaMixin`, `UnitPopupGamepadInteractButtonMixin`,
  `CatalogShopSetupGamepad`, `GAMEPAD_TALENT_ADD_POINT/REMOVE_POINT/APPLY`,
  `DELETE_GOOD_ITEM_GAMEPAD`, `DIALOG_CONFIRMATION_PROMPT_GAMEPAD`,
  `CONFIRM_CHAR_DELETE_INSTRUCTIONS_GAMEPAD`, `MAP_PIN_SHARING_TOOLTIP_GAMEPAD`,
  `SetGamePadCursorControl`, `GAMEPAD_SMARTNAV_CURSOR_COLOR`. `AuctionHouseFrame` carries
  focus-navigation fields (`StartFocus`, `FocusJumpHint`, `LockInFocus`) while open;
  its tabs do not. Account SavedVariables include `Blizzard_GamepadSmartNavigation.lua`.
  Names absent from the gamepad list: Gossip, Trade, Bank, Mail inbox, Talent frame,
  World map, Settings, LFG listing, StaticPopup (they may still be navigable through
  SmartNavigation generically [A]).
- **S5** Local files (read only): account `bindings-cache.wtf` is **0 lines** and no
  character folder has one; account `config-cache.wtf` has `SoftTargetInteractRange 10`,
  `SoftTargetInteractArc 0`, `SoftTargetEnemyArc 2`, `GamepadCameraSaved*`; no
  `GamePad*` CVar in `Config.wtf`. `~/.config/tehuti/steam_proton/context.toml`:
  passthrough + virtual pad, push-to-talk `record` (Share).
- **S6** Repo: `src/mimiron/router.clj` (channels say/party/guild/raid/battleground/
  yell/general; voice actions screenshot, spellbook, bags, map), `bindings.clj` (default
  keys only for those five actions), `addon/Mimiron/{Mimiron,Link}.lua`, CAPABILITIES.md,
  docs/notes/*.md.
- **S7** GitHub issues magnus-encoded/mimiron #1 (chat router v1), #2 (charter: login and
  character names via tehuti OSK; macros, addon settings, combat by voice out of scope;
  social commands and mail/search by voice "not yet specified"; comment: OSK sends `@`
  as `2`; comment: "type <text>" voice command parked), #3 (playtest, no results
  recorded yet), #4 (speech hints and slot patterns). tehuti #527 (Xwayland keeps US
  layout, so OSK `@` reaches WoW as `2`), #521 (physical mouse fallback), #484 (virtual
  pad also a keyboard), #62 (modal pad capture), #63 (overlay/status notices), #526
  (speech.hints).

Note: issue #2 still says "No WoW addon", but `addon/Mimiron` exists under the owner's
exceptions of 2026-11-09 (guild names) and 2026-11-11 (game link) in fair-play.md.
Update #2 when convenient.

## Gap map

| # | Activity | Status | Evidence |
|---|---|---|---|
| 1 | Launcher (Battle.net) | Gap-C if used; avoidable | `wow-forever` launches Wow.exe directly [V, AGENTS.md]; launcher is Chromium, ignores the virtual pad, tehuti #521 wants a mouse fallback [V]. Launcher not needed for play [A]. |
| 2 | Login (email, password) | **Gap-K** (OSK; broken today) | Login fields are text; charter routes them to tehuti OSK [V, #2]; OSK `@` arrives as `2` under Xwayland [V, #2 comment, tehuti #527]. Add-ons don't run on glue screens, so Mimiron cannot help in game [A, standard WoW]. |
| 3 | Character select / create / delete | WoW for select; **Gap-K** for names | `CONFIRM_CHAR_DELETE_INSTRUCTIONS_GAMEPAD` exists [V, S4]; select nav assumed [A]. Main and secondary name fields need text [V, #2 comment]. AddOns list (enabling Mimiron's add-on) pad-reachable? [A] |
| 4 | Movement, camera | WoW | S1 [V]. |
| 5 | Combat, targeting | WoW | LB/RB targeting, bar paging, reticle, flyouts [V, S1/S4]. Ground-targeted placement via reticle [A]. Raid marking in options [V, S1]. Combat by voice out of scope [V, #2]. |
| 6 | Action bars, spellbook, talents | WoW (+ Mim voice opens spellbook) | Crossbar edit frame, bind-to-bar context action, talent add/remove/apply prompts [V, S4]; "open spellbook" voice [V, router.clj]. Voice-assign a spell to a button is a charter idea, not built [V, #2]. |
| 7 | Looting, group loot rolls | WoW | "refined looting" [V, S1]; `GamepadGroupLootRollFrameMixin` [V, S4]; soft-target interact CVars set [V, S5]. |
| 8 | NPC dialogs, quests, gossip | WoW (quests); gossip [A] | `QuestFrame_SetupGamepad` [V, S4]; no gossip-specific symbol [V], SmartNavigation assumed [A]. |
| 9 | Vendors, repair, buyback | WoW; quantity entry Gap-K? | `MerchantFrame_SetupGamepad` [V]. Buying N of a stack uses a typed count [A]. |
| 10 | Bags, bank, split stacks | WoW (bags); bank [A]; split **Gap-K?** | Bag bar, backpack, keyring, item pickup cursor [V, S4]; LB+RB+B opens backpack [V, S1]; voice "open bags" [V]. Stack split takes a typed number [A]. "interface updates are ongoing" for bags [V, S1]. |
| 11 | Mail | Nav WoW [A]; **Gap-K** for recipient, subject, body, money | `SendMailScrollFrameGamepadFocusAreaMixin` [V]; fields are text [A, standard UI]. Mail by voice "not yet specified" [V, #2]. |
| 12 | Auction house | Nav partly WoW; search, sort, pick, quantity, price and listing time by voice (built, exception 3, #6) | `AuctionHouseFrame` focus fields while open, tabs without [V, S4]. Search box and price fields are text [A]. |
| 13 | Trade | [A] nav; **Gap-K** for gold | No trade gamepad symbol [V, S4]. Money input is text [A]. |
| 14 | Group finder, party, raid, invites | WoW for role poll, guild invite, raid frames, unit popup; **Gap-K** for invite-by-name and listing text | Symbols [V, S4]. `/invite Name` needs typing; social voice commands wait on Blizzard's answer [V, #2]. Accepting invites assumed via popup nav [A]. |
| 15 | Popups, confirmations | WoW | `DIALOG_CONFIRMATION_PROMPT_GAMEPAD`, `DELETE_GOOD_ITEM_GAMEPAD`, `COLDSWAP_TEXT_CONFIRM_GAMEPAD` [V, S4] suggest pad variants of type-to-confirm dialogs [A]. |
| 16 | Map, navigation, waypoints | WoW open/close (+ Mim voice "open map"); pins [A]/Gap-C? | voice [V, router.clj]; `MAP_PIN_SHARING_TOOLTIP_GAMEPAD` [V]; placing a waypoint may need the pad cursor [A]. |
| 17 | Settings, keybinding | WoW for gamepad options and bar binds | Options > Gameplay > Gamepad, Edit Mode bar options [V, S1/S2]. Keyboard keybinding panel irrelevant. First enabling "Gamepad (Alpha)" before the pad works: needs a mouse/keyboard once [A]. |
| 18 | Macros | **Gap-K**, out of scope | Macro text editor [A]; macros out of scope [V, #2]; fair play bans injecting macros [V, fair-play.md P5]. |
| 19 | Emotes, social slash commands (/dance, /roll, /who) | **Gap-K** | No route in Mimiron [V, router.clj]; radial context menu exists [V, S4] but emote coverage unknown [A]. Waits on Blizzard's answer [V, #2]. |
| 20 | Chat: channels | Mim | Dictation, sticky channel, A sends, B clears and cancels [V, router.clj]. Channel words misheard [V, #4]. |
| 21 | Chat: whisper, reply | Mim (done) | Built 2026-11-12: `reply` channel (`/r`) and "whisper <name>" for party and guild names (118da87, a0b477f) [V, router.clj]. Name recognition improves later with #4 / tehuti #526. |
| 22 | Chat: fix a misheard draft | Gap (cancel and redo works) | No word editing; draft-in-bar proposal [V, draft-in-bar.md]. Not a keyboard blocker: B then redictate. |
| 23 | Chat: item/quest links, clicking names | Gap-C | Links are inserted by shift-clicking items and names are clicked in chat [A]. |
| 24 | Mimiron's own add-on commands (`/mimiron guildnames on`, `link off`, `status`, `ptt`) | Mim (done) | Built: a fixed phrase table drafts each whole command for A ("guild names on", "link off", "mimiron status", "roll", "reload ui") (7eb828b; ptt phrases 3e89e1b) [V, router.clj `commands`]. Debug verbs `/mimiron probe` and `/mimiron focus` and the "mimiron probe" phrase removed by owner ruling 2026-11-14 (#14, 9d90b7f); the add-on clears their saves at login. |
| 25 | `/reload`, `/logout`, `/console` CVars | Mim for `/reload` (game link only); rest **Gap-K** | `/reload` only on the add-on's request [V, link.clj, fair-play.md]; game link blocked on tehuti `screen_probe` [V, game-link.md]. `/console GamePad*` tweaks need typing [V, S3]. |
| 26 | Cinematics, shop | WoW | `GamepadCinematicSkipButton`, `CatalogShopSetupGamepad` [V, S4]. |
| 27 | Screenshots | Mim | voice "screenshot" [V, router.clj]. |
| 28 | Mimiron voice actions vs bindings | Mim (done, #9) | Built 2026-11-14 (9d90b7f): Mimiron reads WoW's own `bindings-cache.wtf` read only, `bind KEY ACTION` lines only, again on each WoW focus and before each phrase when the file changed [V, bindings.clj `watcher`]. The player's key wins, else the default while unbound elsewhere. On disk 2026-11-14 the account file (`WTF/Account/<account>/bindings-cache.wtf`) exists but is empty (0 bytes) and no character (`<account>/<realm>/<character>/`) has one [V], so today every voice action uses the defaults. Character-specific bindings need `MIMIRON_BINDINGS`: the files don't say which character is logged in. |
| 29 | Opening panels: character, reputation, honor, talents, professions, quest log, guild, friends, collections, currency, raid, group finder | Mim (voice), defaults [A] | Built 2026-11-14 (a9c2e9d): "open <panel>" presses that panel's binding, one key, never into a draft [V, router.clj `voice-action-bindings`]. Action names from WoW Forever's `Bindings_Camelot.xml` (wow-ui-source `forever`) [V]; default keys are retail's (C U H N K L J O Shift-P) [A], since client defaults aren't in the UI source. Currency, raid, group finder have no default and need a binding. The probe check (R11) is dropped with `/mimiron probe` (#14); a rebind now reaches voice through `bindings-cache.wtf` (row 28), so a wrong default only matters until the player binds that panel. The pad's own LB+RB chords cover backpack, quest tracker, chat, buffs [V, S1]. |

Mail (row 11) is used to send items, with or without cash on delivery, not for communication, so its text needs are a recipient name and amounts (owner, 2026-11-12).

## Work split per gap (Mimiron side / tehuti backend)

"Ours now" = buildable today in the plugin and add-on without anything new from tehuti.

**G-login (rows 2, 3): credentials and character names.**
- Mimiron side: nothing in game (glue screens run no add-on). A powerline hint
  "use the on-screen keyboard" when the title is WoW and no add-on session has been seen.
- tehuti backend: fix #527 (apply tehuti's keymap to Xwayland; no protocol). An OSK that
  can be raised while WoW owns the pad, see G-osk. Optional plugin hint:
  `{"method":"osk.suggest","params":{"reason":"text_field"}}` (core shows a prompt; the
  player opens it with one press).

**G-osk: reaching the OSK while the pad is passed through.**
- Mimiron side: none.
- tehuti backend: a core chord to open the OSK that temporarily captures the pad (#62),
  e.g. `{"method":"pad_capture","params":{"owner":"osk","release_on":"osk_closed"}}`
  core-internal; text goes out as `text` with modifiers kept (#527, draft-in-bar note).

**G-fields (rows 9-14): in-game text fields: mail To/Subject/body/money, AH search and
prices, trade gold, stack counts, LFG listing.**
- Mimiron side (ours now, needs an owner ruling): voice `type <words>` builds a chat
  draft `/mim fill <words>`; A sends it (unchanged fair-play shape: one utterance, one A,
  one slash command). The add-on remembers the last edit box that had focus
  (`OnEditFocusGained` hooks) and calls `SetText` on it. Numbers by voice ("fill 25
  gold" → digits). This is the add-on acting on the UI, beyond "state sync", so it needs
  the owner's ruling and a line in fair-play.md. Risk: Enter while a field has focus may
  go to the field, not open chat (question R3).
- tehuti backend (better UX, later): game-link flag 16 "edit box focused" over
  `screen_probe` (already drafted, game-link.md) lets Mimiron send the words as a plain
  `text` action straight into the focused box, no chat line. Needs `screen_probe.watch`
  / `screen_probe {cells}` as drafted.

**G-whisper (row 21): `/w Name` and `/r`.**
- Mimiron side (ours now): add `reply` (`/r`) to `channels`; "whisper <name>" sets a
  per-draft target `/w Name`, names checked against party (game link) and guild names
  (opt-in). Same draft and A rules.
- tehuti backend: name recognition via `speech.hints {hotwords:[...]}` (#526) and slot
  patterns (#4): `{"method":"speech.patterns","params":{"patterns":[{"id":"whisper",
  "text":"whisper {name}","slots":{"name":["Bob","Alia"]}}]}}`; the speech request then
  carries `{"pattern":"whisper","slots":{"name":"Bob"},"rest":"..."}`.

**G-commands (rows 19, 24, 25): slash commands (Mimiron's own toggles, /roll, emotes,
/invite, /console).**
- Mimiron side (ours now): a fixed phrase table that drafts a whole command for A, e.g.
  "guild names on" → `/mimiron guildnames on`, "roll" → `/roll`. Emotes and `/invite`
  wait on Blizzard's answer (#2); the code shape is the same. No free-form `/console`.
- tehuti backend: slot patterns (#4) for `invite {name}`; `notice` for feedback (CAPABILITIES).

**G-edit (row 22): correcting a misheard draft.**
- Mimiron side: word-level draft model and single post action (draft-in-bar.md "Needs
  from Mimiron"); can be built and tested now, but invisible without the bar.
- tehuti backend: draft text in the power bar, e.g.
  `{"method":"status","params":{"text":"Guild","draft":{"words":["hello","there"],"selected":1}}}`
  (#63/#447), and right-stick capture while a draft is open (#62).

**G-cursor (rows 1, 16, 23, ground targeting): cursor-only spots.**
- Mimiron side: voice "cursor" / "cursor off" pressing a binding that toggles WoW's pad
  cursor, if one exists (question R8). Item links: none (would need reading the game).
- tehuti backend: #521 physical mouse fallback (launcher only); #129 voice pointing is
  screen reading and must stay off for WoW (fair-play P4).

**G-bindings (row 28): voice actions ignore the player's rebinds.**
- Mimiron side: read WoW's `bindings-cache.wtf` read only, re-read on focus and on change.
  **Done 2026-11-14 (#9, row 28).** **Done 2026-11-14 (row 29):** voice actions for character,
  reputation, honor, talents, professions, quest log, guild, friends, collections, currency,
  raid and group finder. Game menu is left out: its key is Escape, which speech never
  presses, and the pad's Menu button opens it (S1).
- tehuti backend: none.

**G-enable (row 17): first-time "Gamepad (Alpha)" toggle.**
- Mimiron side: setup docs only (Mimiron must not write WTF files, fair-play P5).
- tehuti backend: #521 mouse fallback, or the player uses the pad cursor if WoW offers
  it before enabling (question R1).

## Questions for the runtime agent

Ask Magnus to perform the action; never inject input (AGENTS.md rules).
- R1. Is gamepad enabled through Options "Gamepad (Alpha)", and which `GamePad*` CVars
  are set where? None appear in `Config.wtf` or the account `config-cache.wtf`.
- R2. Can tehuti's OSK be opened over fullscreen WoW while the pad is passed through,
  and does its text reach the login and character-name fields (with the #527 workaround)?
- R3. With a WoW edit box focused (mail To), does Enter open chat or go to the box?
  Does Escape clear field focus without closing the mail frame?
- R4. Which screens can SmartNavigation reach fully: gossip, trade, bank, mail inbox,
  LFG listing, talents, settings, AH tabs, character-select AddOns list?
- R5. Ground-targeted spells: reticle or cursor? Map waypoint placement: pad path?
- R6. Where does WoW Forever keep keyboard bindings, given the empty `bindings-cache.wtf`?
  Mimiron now re-reads that file on focus and change (row 28). To confirm it is the store:
  rebind one panel key in WoW's Key Bindings menu, press Okay, and check the file's size (not
  its content) grows; then "open <panel>" should press the new key.
- R7. Stack split, buy quantity, trade gold and AH prices: does the pad offer a stepper,
  or only a text field?
- R8. Is there a binding or button that toggles the pad cursor (`SetGamePadCursorControl`)?
- R9. Delete-item and other "type to confirm" popups: is there a pad path (S4 strings)?
- R10. Issue #3: record the playtest list there; it would replace most [A] marks above.
- R11. Dropped 2026-11-14 with `/mimiron probe` (#14); no probe ever saved `binding.*` lines,
  so the defaults in `src/mimiron/bindings.clj` stay retail's [A]. Still worth a playtest: say
  each "open <panel>" phrase (row 29) and note which panel opens; a wrong one is fixed by binding
  it in WoW (row 28) or by correcting `default-keys`.

## Top 5: what most blocks "no keyboard ever"

Ranked by how often a player hits it and whether there is any non-keyboard fallback today.
"Ours end to end" = can be finished in Mimiron and its add-on before tehuti delivers.

1. **Login and character names (G-login, G-osk).** Every session; OSK broken for `@`.
   Approach: tehuti fixes #527 and adds a pad-capturing OSK chord; Mimiron only hints.
   One press per key, the player's own text. Ours end to end: **no**.
2. **In-game text fields: mail, AH, trade gold, stack counts (G-fields).** Approach:
   "type <words>" drafts `/mim fill <words>`, A sends, the add-on fills the last-focused
   box: one utterance plus one A gives one message. Ours end to end: **yes**, after an
   owner ruling on the add-on writing a field and the R3 check.
3. **Whisper and reply (G-whisper).** Approach: `reply` and `whisper <name>` channels
   using the existing draft and A send; names from party and opt-in guild lists.
   Ours end to end: **yes** (names get better with #526/#4 later).
4. **Slash commands, incl. Mimiron's own toggles (G-commands).** Approach: a fixed phrase
   table that drafts one whole command for A ("guild names on", "roll"); emotes and
   invite once Blizzard answers. Ours end to end: **yes** for Mimiron toggles and /roll.
5. **No way to reach the OSK or cursor-only spots mid-game (G-osk, G-cursor).** Approach:
   a tehuti core chord that opens the OSK and captures the pad until it closes; one
   press, no plugin input. Ours end to end: **no**.

Build first (ours end to end): 3 (whisper/reply), 4 (command phrases), then 2 once the
owner rules on `/mim fill`.
