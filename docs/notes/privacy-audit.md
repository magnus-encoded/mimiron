# Privacy audit: where a player's words go

Read-only audit, 2026-11-03. Mimiron e67bf6e, tehuti `feat/vpad`.

## 1. Data flow

| Where | What | How long | Who can see it |
|---|---|---|---|
| tehuti speech sidecar, `speech.py:240` | Mic audio as a temp `.wav` (0600, `tempfile`) | Until transcription finishes, then deleted | The user's account |
| speech sidecar → compositor (stdout pipe) | Interim and final transcript | In memory | tehuti only |
| sidecar log, `speech.py:49-58` | Clip byte counts, errors. No transcript text | Appended to `$TEHUTI_LOG_FILE`, default `/tmp/tehuti.log`, forever | Anyone who can read that file |
| compositor tracing, `state.rs:649,3154-3158,3172` | **Full transcript text**, plus mapped action, at INFO (the default, `main.rs:126-136`) | Wherever tehuti's stderr goes (session log / journal), never pruned | User, anyone with log access, anyone the log is pasted to in a bug report |
| compositor → Mimiron stdin, `speech` request | Transcript text, only while WoW has focus (`main.clj:53`) | Per message; not stored | Mimiron |
| compositor → Mimiron, `focus` | app_id and **window title of every focused window** (`plugins.rs:148-149,307-312`) | Mimiron keeps only a boolean `:game` (`main.clj:48-51`) | Mimiron |
| Mimiron state, `router.clj:31` | channel, paused, switching, `:draft` as a **boolean**. Draft text is never kept | Process lifetime; reset on stop and on focus loss (`router.clj:52,81-82`) | Nobody else |
| Mimiron → compositor, actions | `/channel <text>` as a `text` action plus Enter (`router.clj:56-58`) | Per message | tehuti, then the WoW chat box |
| Mimiron `status` | Channel name only (`router.clj:84-88`), blank outside WoW (`main.clj:61-66`) | Until next change | On-screen powerline |
| Mimiron stderr, `main.clj:24-25,86,93` | "bindings from <path>"; `bad line:` + exception message | Inherited by tehuti (`plugins.rs:871`), so same log as above | As compositor log |
| Mimiron reads, `bindings.clj` `cache-file`, `watcher` | `~/.local/bin/wow-forever` (launcher); WoW's own key bindings file, `WTF/Account/<account>/bindings-cache.wtf` (newest account), or the account or character file named in `MIMIRON_BINDINGS`. Only `bind KEY ACTION` lines are kept: spell, macro, item and click bindings (they name the player's own spells, macros, items) and every other line are dropped; a file over 1 MiB isn't read. Reviewed 2026-11-14 (#9): a key-bindings file holds no words, chat or other players, so reading it is fine | Read at start, then again on each WoW focus and before each phrase if its path, time or size changed (one stat otherwise); never while another app has focus; never written, never logged | Mimiron |
| Add-on debug verbs (removed 2026-11-14, #14) | `/mimiron probe` (API presence, binding keys, voice CVars) and `/mimiron focus <label>` saved to `MimironDB` are gone, with the "mimiron probe" phrase. The add-on clears `MimironDB.probe` and `MimironDB.focus` at login | Gone after the next login | Nobody |
| Game link, `src/mimiron/link.clj` | Add-on strip sampled by tehuti: party/raid names, combat/chat/busy flags; overflow names from `Mimiron.lua` `linknames` | Latest frame in memory; names sent to tehuti as `speech.hints` hotwords | Mimiron, tehuti's speech priming |
| Game link voice state, `link.clj`, `main.clj` | Voice chat on, via Discord, keep-dictation bits and the player's PTT key name. Never audio, channel or member names, or speaking state | Latest frame in memory; the key goes to tehuti in `push_to_talk.route` | Mimiron, tehuti |
| Network | None in Mimiron (deps: jsonista only). Whisper runs locally in the sidecar | n/a | n/a |

Mimiron never reads incoming chat: no chat logs, no `WoWChatLog.txt`, no
SavedVariables (sole exception: guild names from `Mimiron.lua`, opt-in via
`/mimiron guildnames on`, `src/mimiron/roster.clj`, in memory only), no screen capture
beyond the game link strip its own add-on draws (`docs/notes/game-link.md`; dormant until
tehuti ships `screen_probe`). Cancelling (East) sends Escape
and clears the boolean; there is no text to clear. Sending clears it too.

## 2. Findings, worst first

1. **tehuti logs every dictated sentence in plain text at the default level.**
   `crates/compositor/src/state.rs:649`, `:3154-3158`, `:3172` (owner: tehuti).
   Every chat line a player says to their guild lands in a log file
   forever. This is the screenshot that kills the product ("it keeps a log of
   everything you say"). Mimiron cannot fix it.
2. **Plugins get the title of every window, not only WoW's.**
   `crates/compositor/src/plugins.rs:148-149,307-312` (owner: tehuti). The
   manifest declares `app_ids: ["steam_proton"]`, yet focus delivers browser
   tab and Discord titles to Mimiron. Mimiron throws them away, but "a WoW
   plugin can see what you're browsing" reads badly, and a malicious plugin
   would not throw them away.
3. **Mimiron's stderr flows into tehuti's log, and `bad line:` echoes an
   exception message** `src/mimiron/main.clj:86` (owner: mimiron). A
   Jackson parse error can quote part of the offending input, which could
   be a `speech` line carrying chat text. Rare, but it would be Mimiron's own
   leak.
4. **Sidecar log defaults to `/tmp/tehuti.log`** `sidecars/speech/speech.py:53`
   (owner: tehuti). No transcript text today, but `/tmp` and append-mode with
   default umask make it a world-readable path any future log line inherits.
5. **Audio briefly on disk** `sidecars/speech/speech.py:240-245` (owner:
   tehuti). 0600 and deleted, but "your voice is written to /tmp" is easy to
   misread. Pass the buffer to faster-whisper in memory instead.
6. **Manifest asks for `key` and `text`** `mimiron.json:13-16` (owner:
   mimiron, vocabulary owned by tehuti #444). Accurate, but there is no
   permission that says "only while WoW is focused", which is what Mimiron
   actually does (`main.clj:53`). The README should say it in words.
## 3. Proposed README privacy promise

- Mimiron only acts while World of Warcraft is the focused window. Anywhere
  else it ignores everything you say.
- It only types what you dictate into WoW chat. It never reads the chat
  other players send you.
- It keeps nothing: once a line is sent or cancelled, Mimiron forgets it.
  No files, no history, no logs of what you said.
- It never goes online. Speech is turned into text on your own computer.
- The only game files it reads are your key bindings (WoW's own
  `bindings-cache.wtf`, key-to-action lines only), and it never changes
  them. Exception, off by default: with `/mimiron guildnames on`, your guild
  members' names from Mimiron's own add-on file; local, never logged, no chat.

## 4. Fixes needed for the promise to be true

True today for Mimiron's own code, except bullet 3 ("no logs") which fails
because of tehuti (finding 1) and Mimiron's stderr echo (finding 3).

- tehuti: log transcripts only at `debug`/`trace`, or log length and session
  instead of text (`state.rs:649,3154-3158,3172`). Treat `Action::Text`
  contents the same in `?action` debug output.
- tehuti: deliver `focus` to a plugin only for its manifest `app_ids`, or
  send a `{matches: bool}` instead of the title (`plugins.rs:148,307`).
- mimiron: log a fixed `bad line` (and maybe the method name), never
  `ex-message` (`main.clj:86`).
- tehuti: move the sidecar log default out of `/tmp` into
  `$XDG_STATE_HOME`, created 0600 (`speech.py:53`).
- tehuti (nice to have): transcribe from memory (`speech.py:240`).
- mimiron: README promise; test that no `speech` text reaches stderr.

## 5. Dev vs release mode

Shape holds, refined against the code. Release is the compiled-in default and
never logs content. Dev is per session, opt-in, and shown as `DEV` on the
powerline. It never comes from a persistent config.
- **Core, not per plugin.** Content leaks are in tehuti (`state.rs:649,3154-3158,
  3172`), and plugin stderr is raw-inherited (`plugins.rs:871`), so a per-plugin
  switch can't cover finding 1, and a careless plugin can bypass it.
- tehuti needs to expose: (a) a `mode: "release"|"dev"` field in `initialize`
  params, so plugins read it from the core and not from their own env.
  (b) Plugin stderr piped, tagged, and line-capped under the same policy, not
  `Stdio::inherit()`. (c) A redacting field type for transcript and `Text`
  actions (logs length/hash unless `TEHUTI_LOG_CONTENT=1`, which itself needs
  dev). (d) A core-owned `DEV` marker, so a plugin can't hide it by
  overwriting its `status` (`plugins.rs:406`).
- Dev logs go to `$XDG_STATE_HOME/tehuti/dev-<session>.log`, 0600, not `/tmp`.
- Mimiron's part: log only method names and counts in both modes. It keeps no
  dev branch of its own.
