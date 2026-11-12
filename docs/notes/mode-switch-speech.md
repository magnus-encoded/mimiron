# Mode switch by voice: why "chat with party" misses, and what fixes it

Measured 2026-11-12 on cachyos with synthetic speech only: no recording or
transcript of the owner's voice was used (privacy-audit.md). Harness:
`tools/speech-eval/`.

## Short answer

- Keep the phrase **"chat with <channel>"**. No other vocabulary tested did
  better once each was matched fairly, and the ones that came close switch on
  ordinary chat lines.
- Prime dictation with these hotwords, in this order:
  `chat with, say, party, guild, raid, battleground, yell, general, reply,
  officer, raid warning, trade, LFG, instance` (34 Whisper tokens of 64; the
  first nine, 19 tokens, are what the tables below measured; the last five
  came later, see "New channels").
- Priming is the biggest lever. Matching a misheard channel word by sound is the
  second, and it works today without any tehuti change.

| matcher | priming | caught, all voices | caught, native English voices |
| --- | --- | --- | --- |
| before (alias map only) | none (as the owner runs today, roughly) | 38% | 55% |
| before | today's live vocabulary | 41% | - |
| before | the nine hotwords | 75% | 92% |
| after (sound match, commit "Catch misheard mode switches…") | none | 60% | 83% |
| after | today's live vocabulary | 59% | 80% |
| after | the nine hotwords | **81%** | **96%** |

"Caught" means Mimiron, already chatting in another channel, switched to the
channel meant. Every miss is typed into the chat box as a line, so a miss
costs a B press. No phrase switched to a wrong channel in any run.

## Why it misses

1. **Whisper mishears the short channel word.** "chat with" mostly survives.
   The channel word, said alone after it with no context, does not:
   guild → gil, gill, gold, guilt, killed; say → safe, same, sick, C;
   raid → ray, rage, right; yell → y'all, yale, yield, yellen;
   battleground → battleround. The trigger drifts less: chet, chap, shut,
   shat, check, "chat would", "chat was".
2. **The live priming is irrelevant.** The installed tehuti (v0.123.0) has
   neither context hotwords nor plugin `speech.hints`. The compositor sends one
   global list to the sidecar: `~/.config/tehuti/vocabulary.txt` (absent),
   then `~/Projects` folder names, skill folder names, every context's
   `[speech]` phrases and app names. The sidecar keeps words until the joined
   string reaches 64 tokens, so in WoW the budget is spent on project names.
   Measured: that list is no better than no priming (41% vs 38%).
3. **Mimiron's planned hints skipped the moment that matters.** They primed
   channel names only before a channel was chosen. A switch is mostly said while
   already chatting, when the hints carried player names instead. Fixed: the
   mode words now lead every list.
4. **The matcher only took exact aliases**, so each new mishearing was a miss.
   Fixed for the slot after a trigger (below).

## Method

- **Speech**: Piper TTS (piper-tts 1.8.0), 11 voices: US lessac, ryan, amy and
  three LibriTTS-R speakers; GB alan and northern English male; Swedish,
  German and Dutch voices speaking English as accent proxies (no Norwegian
  voice was available). Two speeds (0.85, 1.1). Three noise conditions: clean,
  pink noise and babble at 10 dB SNR.
- **Phrases**: 7 vocabularies × 8 channels (`vocabularies.json`), plus 30 made-up
  chat lines that must never switch (`negatives.txt`). 5,016 clips, of which a
  fixed third (hash of the clip name) was transcribed for each priming.
- **Engine**: the same as the live sidecar: faster-whisper 1.2.1, ctranslate2
  4.8.3, model `small`, int8, beam 5, `language="en"`, VAD at 0.3 with the
  no-VAD retry, the sidecar's hallucination filter, hotwords joined by ", " and
  cut at 64 tokens. CPU instead of the GTX 1060; int8 decoding is the same.
- **Primings**: none; own (the vocabulary's own hotwords); live (a copy of
  today's global list, kept off the repo since it names private folders).
- **Scoring**: `score.clj` feeds each transcript to `mimiron.router/speech`.
  "Fair" scores every vocabulary with a matcher that knows it (exact phrase,
  else the phrase closest by sound), since Mimiron's router only knows today's.

Caveats: synthetic voices are cleaner and more regular than a player on a
headset; absolute rates will be lower in game, the ranking should hold. About
180 clips per row, so differences under about 7 points are noise. The sound
match was tuned on these transcripts; its unit tests use heard forms from
them, so the "after" rows flatter it somewhat.

## Vocabularies compared

| vocabulary | example | exact, none | exact, own | fair, none | fair, own | chat lines it would switch on (of 930) |
| --- | --- | --- | --- | --- | --- | --- |
| current | chat with guild | 31% | 74% | 52% | 76% | 1 (Mimiron's router: 0) |
| names | guild | 40% | 67% | 57% | 74% | 32 |
| names-chat | guild chat | 29% | 81% | 55% | 85% | 21 |
| channel-names | channel guild | 36% | 71% | 64% | 80% | 0 |
| distinct | group, local, shout… | 33% | 62% | 46% | 67% | 0 |
| chat-distinct | chat group | 32% | 68% | 56% | 78% | 0 |
| distinct-chat | group chat | 30% | 86% | 49% | 88% | 22 |

- **Channel names alone** are recognised no better and switch on ordinary
  lines (32 of 930). Rejected.
- **"<name> chat"** primes well (85–88%) but switches on chat lines that start
  with a channel word, and would retrain the player. Not worth it.
- **Distinct trigger words** (group, local, shout) did worse than the channel
  names: they are common English and Whisper normalises them freely.
- **"chat with <channel>"** with Mimiron's sound match reaches 81% (96% for
  native voices) primed, with no false switch, and no habit to relearn.

By channel, primed, after the sound match: say 89%, party 80%, guild 73%,
raid 71%, battleground 82%, yell 93%, general 79%, reply 83%. Unprimed, guild
(42%) and reply (52%) are the weakest. By condition, babble noise costs most
(71% primed vs 86% clean). Accent voices stay poor (11% none, 48% primed):
Piper's non-English voices garble English, so read that row as a floor.

## Chat lines that must stay lines

Mimiron's router, after the sound match, switched on **0 of 465** transcribed
chat lines without priming, and **0 of 465** primed with the nine hotwords
(the table above pools both primings: 930 lines).
The unit tests pin the risky ones: "that was safe", "chat with you",
"chat later", "can we chat", "check with the healer", "shout to raid".

## What changed in Mimiron

- `mimiron.sounds`: a consonant skeleton per word ("guild" KLT, "gil" KL) and
  an edit distance. A match must start with the same sound, be within 1 (2 for
  long words) and be strictly nearest.
- `router`: after a chat-like trigger (chat, chet, chap, chart, cat, shat,
  shut, short, check…) and a connector (with, was, would, to, in…), a one- or
  two-word slot is matched by alias, then by sound against the eight channels.
  Pronouns never match. Bare words stay exact.
- `router/mode-hotwords`: the trigger and every channel, in D-pad order (14 words since
  the new channels).
- `main`: `speech.hints {scope: "chat", hotwords}` goes out when initialize
  offers `options.speech_hints` (or the static `live-features` gate), always
  mode words first, then the channel's people, at most 32 entries, and `[]`
  outside WoW. `speech.hints.status` is accepted quietly. Hotword text is never
  logged.

## New channels: officer, raid warning, trade, LFG, instance

Added 2026-11-12. "Chat with <channel>" and the sound match work as above.

| channel | command | said as | WoW Forever has it |
| --- | --- | --- | --- |
| officer | `/o` | officer, officer chat | verified: `ChatTypeInfo["OFFICER"]` |
| raid warning | `/rw` | raid warning | verified: `ChatTypeInfo["RAID_WARNING"]` |
| trade | `/2` | trade, trade chat | assumed: a numbered channel, 2 in the default join order |
| LFG | `/4` | LFG, L F G, looking for (a) group | assumed: a numbered channel, 4 in the default join order |
| instance | `/i` | instance, instance chat | verified: `ChatTypeInfo["INSTANCE_CHAT"]` |

Source: Gethe/wow-ui-source, branch `forever` at 1.60.1 (70888), the same
build as the installed client: `Blizzard_ChatFrameBase/Shared/ChatTypeInfoConstants.lua`.
That file has no BATTLEGROUND type, so `/bg` must reach INSTANCE_CHAT too:
battleground and instance are likely one WoW channel under two names (assumed;
the slash aliases live in GlobalStrings, which the mirror lacks).

- **D-pad order**: the new channels come after the old ones: say, party,
  guild, raid, battleground, yell, general, reply, officer, raid warning,
  trade, LFG, instance. The order is open for the owner.
- **Channels the player can't use** still switch the mode: officer without the
  guild rank, raid warning without lead or assist, trade outside a city. The
  line goes out and WoW answers with its own error. Mimiron does not read the
  rank or the zone to know better (fair-play.md, principle 4).
- **Hotwords**: the five words follow the old nine, so the old ones keep their
  place if a cap cuts the list. LFG is spelt in capitals, as Whisper writes it.
  The plugin's `speech.hints` now leaves 18 entries for names instead of 23.
  Officer chat is primed with guild names, like guild.
- **Sound match**: now only against channels with as many words as were heard.
  With "trade" (key TRT) added, the heard form of "chat later", "chat with out
  there", matched trade by sound; requiring the same word count fixes that.
  Rescoring the transcripts above with the new router: switch phrases unchanged
  (81% primed, 96% native; one live-primed clip lost), 0 of 930 chat lines
  switched.
- `"trader"` is never a channel: "chat with the trader" is a chat line.

Measured on cachyos, 2026-11-12, with the same harness, voices, speeds and noise:
"chat with <word>" for the five words, every clip (330), with no priming and
with the 14 hotwords, plus the 30 chat lines (a third, 458 clips) primed with
the 14 hotwords. About 66 clips per channel and priming, so differences under
about 12 points are noise.

| priming | caught, all voices | caught, native | wrong channel | chat lines switched |
| --- | --- | --- | --- | --- |
| none | 59% | 79% | 0% | - |
| the 14 hotwords | **83%** | **98%** | 1% | 0 of 458 |

By channel (none / primed): officer 61% / 82%, raid warning 58% / 82%,
trade 62% / 82%, LFG 48% / 80%, instance 65% / 88%. The two wrong switches
were primed "chat with trade" clips heard as "chat with LFG" and "chat with
raid": the hotwords pulled Whisper to another listed word. Frequent misses,
for later aliases if they show up in game too: "raidwarning" (one word),
"insta", "left g" and "list g" for LFG, "or fickle" for officer.

## Live versus planned in tehuti

| piece | state |
| --- | --- |
| Sidecar `vocabulary` command, 64-token cut | live (v0.123.0) |
| Global vocabulary (projects, skills, context phrases, apps) | live; this is the junk priming |
| Context `[speech] hotwords` | planned, #526 (open). Today `[speech]` maps phrases to actions |
| Plugin `speech.hints {scope, hotwords}` and `speech.hints.status` | planned, #526; cap 64 entries of 48 chars, config words reserved first |
| `options.speech_hints` in initialize | to ask for with #526 |

Note the two caps: the sidecar cuts at 64 *tokens*, #526 caps at 64
*entries*. The 14 mode words plus 18 names fit the entry cap; whether the
names fit the token cap depends on the names, which is why the mode words go
first.

## For seshat

Draft: `docs/notes/seshat-wow-speech-hotwords.toml`. Once #526 lands, add
`[speech] hotwords` to the WoW context, have the core advertise
`options.speech_hints`, and keep the global project and skill vocabulary out
of a context that declares its own hotwords.

## Rerun

On a machine other than the gaming one:

    tools/speech-eval/run.sh VENV VOICES_DIR OUT_DIR [LIVE_VOCABULARY_FILE]

VENV needs faster-whisper 1.2.1, av 18.1.0 and piper-tts; VOICES_DIR the Piper
voices named in `synth.py`. Four cores take about four hours at a third of
the clips (`SAMPLE=3`).
