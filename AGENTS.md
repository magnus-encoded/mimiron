# Mimiron

A tehuti plugin for World of Warcraft Forever: it routes chat by gamepad and voice.

## Before you change anything

- Changing chat handling, pad overrides or logging: read `docs/notes/privacy-audit.md` and `docs/notes/fair-play.md` first. Every game input comes from one deliberate player action, and message content is never logged.
- `~/.config/tehuti` belongs to the seshat session. Draft config changes and send them there; don't edit them yourself.
- Plugin protocol and tehuti background: `docs/notes/landscape.md`. State at handoff: `docs/notes/handoff.md`.

## Agent skills

### Issue tracker

Issues are GitHub Issues on magnus-encoded/mimiron. See `docs/agents/issue-tracker.md`.

### Triage labels

The five default labels: needs-triage, needs-info, ready-for-agent, ready-for-human, wontfix. See `docs/agents/triage-labels.md`.

### Domain docs

Single-context: one `GLOSSARY.md` and `docs/adr/` at the repo root. See `docs/agents/domain.md`.
