# O15 robustness audit — 2026-12-06

Lane: `codex/lane-2`, rebased onto local `main` at `d198ae7`.
Tests run exclusively on `cachyos`, in `/tmp/mimiron-o15-lane2`.

## Input boundaries and fixes

- `main/read-lines` bounds stdin lines at 65,536 characters and drains oversized lines.
  `main/run` catches JSON decoding and routing exceptions, checks known message shapes,
  and logs only exception class, known method name and length. Malformed, empty and
  unknown JSON recovers to the next valid request without game actions.
- `main/handle` gates speech, verb, button and pad events on WoW focus; an unknown
  app ID clears that gate. `router/focus` changes state without returning actions.
- `router/speech` previously threw NullPointerException or ClassCastException on
  non-string direct input. It now refuses that input without changing state.
- `router/button` previously treated non-boolean truthy values as a press, allowing
  a draft to be sent. An unknown source could also cancel a draft. It now requires
  a known source, string button name and boolean press/release value.
- `bindings/cache-file`, `read-cache` and `watcher` tolerate missing, empty, corrupt
  and oversized binding caches. Tests also cover deletion after a successful read.
  Existing default-key fallback remains; `open currency` with no binding emits nothing.
- `fill/prepare` previously threw on non-string direct input. It now returns nil.
  Mail and quantity parsing receive strings through `router/speech`.
- Long punctuation, 60,000-character fills, huge coin amounts and unexpected scripts
  produce no actions in the tested inactive-chat state. Existing invariant tests
  independently model the chat box and ensure speech does not submit a draft.

The direct-call exceptions were already blocked by the wire's string validation;
no production JSON-triggered crash was reproduced. No content logging was added.

## Verification

Before the fixes, the new targeted suite reproduced 10 exceptions and six action
assertion failures in six tests. After fixes and adding the generated speech test:

`ssh -F /home/magnus/.ssh/config cachyos 'cd /tmp/mimiron-o15-lane2 && clojure -M:test'`

235 tests, 32,570 assertions, zero failures/errors. Seven new tests include 200
seeded malformed-parameter cases and 300 seeded speech/fill cases. The existing
300-case generative invariant suite is green. Lua fixtures ran without skip notices.
An earlier full-suite transfer omitted `mimiron.json`; its sole error was fixed by
including the manifest in the snapshot, then rerunning the entire suite.

## Fill issue coverage

Read all four open issues and their comments. Each comment says the feature landed
as `166beab`, was deployed, and awaits in-game verification. No issue was changed.
`ab5398` is not a local commit object; it appears in the merged worktree name
`worktree-agent-ab5398496fabf544f` (`6785adf`). The feature commits below and the
follow-up history through `78b13d3` were inspected instead of asserting that the
literal requested revision range resolves.

| Issue | Verdict | Covered | Remaining gap |
| --- | --- | --- | --- |
| [#20](https://github.com/magnus-encoded/mimiron/issues/20) | gap | `ab650e8` plus focus/punctuation fixes: A-confirmed focused field fill, fixed feedback, router/privacy/Lua fixtures; fair-play exception widened | Privacy audit has no general focused-field fill data-flow entry; the required real mail-subject demo remains unverified. |
| [#21](https://github.com/magnus-encoded/mimiron/issues/21) | gap | `ec23d98`, `71a10d2`, `166beab`: numbers, mixed words/digits, all coin orders, cap/overflow checks | `fill/prepare` preserves malformed numeric-looking phrases such as `twenty nonsense`, `25 gold garbage`, `1.5` and `one hundred hundred`; tests explicitly expect them to be drafted as free text. This does not meet the issue's blanket refusal criterion. |
| [#22](https://github.com/magnus-encoded/mimiron/issues/22) | gap | `3e55c3b` and follow-ups: recipient, subject, body and bounded gold; A confirms the fill, no SendMail callback | Gap-map row 11 still says Gap-K; in-game verification remains outstanding. |
| [#23](https://github.com/magnus-encoded/mimiron/issues/23) | gap | `626d821` and follow-ups: trade gold, stack split, vendor quantity; visible-target guards, no accept/buy callback | Gap-map rows 9, 10 and 13 retain quantity/gold gaps without the required re-check; in-game verification remains outstanding. |

## Causality exception requiring an owner decision

`link/observe` can return Enter, `/reload`, Enter after sampled game-link state has
requested a reload for five seconds. `main/handle` forwards those actions from a
`screen_probe` event without a player button or utterance. This is explicitly
owner-approved in fair-play.md, but conflicts with O15's literal every-input-needs-
a-deliberate-player-action invariant. The new malformed-input tests do not prove
that stricter invariant for this existing exception. Asked the owner whether to
remove automatic reload or preserve and report the exception.
