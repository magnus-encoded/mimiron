# screen_probe: contract for the tehuti core

For seshat (tehuti #626, ADR 0009). Mimiron's side is built and tested against a fake
core (`test/mimiron/screen_probe_test.clj`). Background and the owner's ruling:
`docs/notes/game-link.md`, fair-play.md rule 4.

## 1. Capability: initialize `options`

The core advertises the feature in the initialize request, the same way as
`options.action_submission`:

```json
{"jsonrpc":"2.0","id":0,"method":"initialize","params":{"protocol_version":0,"encoding":"json","core_version":"0.0.0","options":{"screen_probe":"screen_probe.watch"}}}
```

Mimiron treats any `options.screen_probe` that is present and not `false` as the offer.
**Proposal, seshat to confirm the name and value.** Advertise it only when the user has
granted the `screen_probe` permission (ADR 0009) for this plugin. Without it, Mimiron
sends nothing new and ignores any `screen_probe` notice; today's behaviour is unchanged.

The manifest (`mimiron.json`) gets `"screen_probe"` in `permissions`, plus the bounds if
ADR 0009 puts them there, only once the core accepts the permission. A strict core
rejects unknown permissions.

## 2. Plugin → core: `screen_probe.watch`

Sent once, right after the initialize reply:

```json
{"jsonrpc":"2.0","method":"screen_probe.watch","params":{"x":2,"y":2,"step":4,"count":64}}
```

- Sample `count` points at `(x + i·step, y)` for `i = 0 … count-1`. Mimiron's are
  x = 2, 6, … 254 at y = 2: the centres of 64 cells of 4×4 pixels.
- Coordinates are the **focused window's buffer pixels**, origin at its top-left. Never
  screen coordinates: a tiled WoW window sits at screen (864, 16) and the strip is still at
  buffer (0, 0) (screenshot 2026-11-11).
- Bounds (seshat, #626): one row, at most 64 points, all inside the top-left 256×16.
  A watch outside them is refused (an error, or `action_rejected`-style log); Mimiron's fits.
- A later watch replaces the earlier one. A plugin restart starts with no watch.

## 3. Core → plugin: `screen_probe`

```json
{"jsonrpc":"2.0","method":"screen_probe","params":{"cells":[[68,221,51],[17,0,17],[34,170,0],"… 64 in all"]}}
```

- `cells`: exactly `count` entries, in watch order, each `[r, g, b]` as integers 0–255.
  A fourth value (alpha) is ignored. Anything else is dropped by Mimiron.
- Only for a window matching the plugin's `app_ids`, only while that window has focus.
  Nothing while unfocused, nothing for other apps.
- Timing: on change, sampled at about 4 Hz, and **at least once per second** while
  focused even when nothing changed. Mimiron's reload rule counts time from these
  notices (5 s warning, 60 s timeout), so the heartbeat matters.
- Pixels as the client drew them (buffer, before compositor effects). If the core can
  only read composited output: a uniform per-channel dim is tolerated (an unfocused tile
  measured at ×0.67); offsets, blur or scaling are not.

## 4. What Mimiron does with it

Decodes the add-on's frame (`src/mimiron/link.clj`, wire format in
`addon/Mimiron/Link.lua`): party names, combat, chat box open, busy, wants a reload. The
only input it can cause is `/reload` (Enter, text, Enter) as an `actions` notice, under
the rules in fair-play.md. Nothing is logged except error class, method and line length.

## 5. Fixtures

Drawn by the real `Link.lua` under a stub WoW API (`test/fixtures/draw-strip.lua`, which
lists the commands). Each is the exact `cells` array the core should deliver:

| File | Frame |
|---|---|
| `test/fixtures/link-strip.edn` | Session 42, in combat, party Ana and Bjørn |
| `test/fixtures/link-strip-overflow.edn` | Session 7, 20 raid names, overflow (`p=+`), wants a reload |
| `test/fixtures/link-strip-overflow-saved.edn` | Session 8, the same raid after the reload; no reload wanted |

EDN vectors of `[r g b]`; replace spaces with commas for JSON.

## 6. Conformance checklist for the core

1. No `options.screen_probe` unless the permission is granted for this plugin and app.
2. A watch inside the bounds is accepted; one with `count` > 64, two rows, or a point
   outside 256×16 is refused and nothing is sampled.
3. With a test client that draws `link-strip.edn` as 4×4 cells from its top-left, the
   notice's `cells` equal the fixture exactly, both fullscreen and tiled.
4. Same for a window at a non-integer output scale or a non-zero screen offset.
5. Notices stop within one sample period of focus leaving the window, and none are sent
   for windows outside `app_ids`.
6. With a static strip, notices arrive at least once per second; with a changing strip,
   the change arrives within about 250 ms.
7. Each line stays under the 64 KiB cap (64 cells is about 1 KiB).
8. Feeding the fixtures into Mimiron (`clojure -M:test`, `screen-probe-test`) gives one
   warning, then one `/reload` after 5 s, then a cleared status on the new session.

## Open for seshat

- The `options.screen_probe` name and value (section 1).
- Whether the bounds live in the manifest, and in what shape.
- `steam_proton` covers every Proton game, so a grant per app_id is broader than WoW
  (game-link.md). The grant question needs a narrower match, e.g. the title.
