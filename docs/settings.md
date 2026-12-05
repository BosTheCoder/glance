# Settings

Everything in the right-click menu is saved to `glance.json` next to `Glance.exe`. The file is watched, so hand edits apply straight away without a restart. **Theme → Custom colours…** opens it in your default editor.

| Key | Default | Meaning |
| --- | --- | --- |
| `Theme` | `"Graphite"` | `Graphite`, `Midnight`, `Ocean`, `Forest`, `Plum`, `Ember` or `Light` |
| `Tint` | `null` | Custom background colour, overriding the theme's. Any WPF colour: `"#1E1B4B"`, `"#801E1B4B"` (with alpha), `"Teal"` |
| `Text` | `null` | Custom text colour, overriding the theme's |
| `Glass` | `"Clear"` | How much tint sits on the acrylic: `Clear`, `Frosted` or `Solid` |
| `IdleOpacity` | `0.5` | Whole-window opacity when you're not hovering (`0.1`–`1`) |
| `Docked` | `null` | `"Left"`, `"Right"` or `"Top"` while it's shrunk to a strip on that screen edge. Throw it sideways or upwards, or push it mostly off an edge, to dock. At the top, the events sit side by side. Click the strip to bring it back |
| `DockCount` | `2` | Events shown in the side strip (1–5): what's on now with time left and a bar, then what's next |
| `DockOpacity` | `0.75` | Strip opacity when you're not hovering it |
| `Width` | `300` | Widget width. Also set by dragging the corner |
| `IdleWidth` | `null` | Width when not hovered (Compact view). `null` means the same as `Width`. Set it by dragging the dashed corner that appears while it's expanded: sideways for the width, down or up for more or fewer Up next rows |
| `ListHeight` | `320` | Maximum height of the expanded agenda. Also set by dragging the corner while it's expanded |
| `Scale` | `1.0` | Text size multiplier |
| `Pinned` | `true` | Always on top |
| `ShowInTaskbar` | `true` | `false` also hides it from Alt+Tab |
| `Hotkey` | `"Win+Shift+G"` | Global hide/show shortcut. Modifiers are `Ctrl`, `Alt`, `Shift` and `Win`, plus any key name (`G`, `Space`, `F9`, `1`). `""` means none. If another app already owns it, the widget says so and you can pick another one |
| `Calendars` | `null` | Calendar IDs to show. `null` means the ones ticked in Google Calendar |
| `AllDay` | `"Always"` | Today's all-day events: `Always` (chips under the clock), `Hover` (chips only while expanded) or `List` (rows at the top of the agenda) |
| `View` | `"Compact"` | `Compact` opens the agenda on hover. `Full` keeps it open all the time, which is handy on a spare screen. Idle fading still applies. `Screen` fills the monitor it is on (above the taskbar) behind every other window, like a live wallpaper: a big clock, the agenda always open, no fading, no dragging. Pick another view to put it back where it was |
| `NextCount` | `1` | Upcoming events shown under "Next" (1–7) |
| `MaxEvents` | `10` | Events in the expanded list. `0` means all |
| `DaysAhead` | `7` | How far ahead to look. `0` means today only |
| `Clock24` | `true` | 24-hour times |
| `Focus` | `false` | Show your TickTick focus time (pomodoros and stopwatch) as a chip under the clock, with time per task while expanded. Turning it on asks you to sign in to TickTick (TickTick's MCP needs read and write even to read focus time). The chip shows today; clicking steps to this week (from Monday), then last week, and it goes back to today 5 minutes after the last click |
| `Travel` | `true` | Public transport times for "Travel" events ([docs/travel.md](travel.md)) |
| `TravelBuffer` | `5` | Minutes to get ready, taken off each departure to give the leave time |
| `Places` | `null` | Extra named places for travel events, e.g. `{"Gym": "PureGym, 1 High St, London E16 1AA"}`. They override places learned from your calendar |
| `RefreshSeconds` | `60` | How often to check Google for changes. Google can't push updates to a desktop app, so Glance polls |
| `HeadsUpMinutes` | `5` | Amber heads-up this many minutes before the current event ends or the next starts: a "Next: …" (or "Ending: …") banner, one pulse and a chime. `0` turns it off |
| `Reminders` | `true` | Show events' own Google popup reminders as blue banners |
| `Sound` | `"Reminders"` | `Off`, `Reminders` (heads-ups and reminders) or `All` (starts too). Uses the Windows notification sound |
| `Shake` | `"Reminders"` | A quick sideways shake to catch your eye: `Off`, `Reminders` (heads-ups and reminders) or `All` (starts too) |
| `AlertsReveal` | `true` | Bring the widget back for an alert if you've hidden it |
| `PausedUntil` | `null` | Set by right-click → **Pause**: hidden and silent until this time, then back. `null` = not paused |
| `BigAlerts` | `40` | Starts and reminders also open a page in the middle of the screen, this % of the screen's width (of a 16:9 slice on an ultrawide): `0` (off), `30`, `40` or `50` |
| `Left`, `Top` | `null` | Position. `null` means top-right of the primary screen |

"Start with Windows" isn't in this file. It's the `Glance` value under `HKCU\Software\Microsoft\Windows\CurrentVersion\Run`.

## Example: a custom indigo glass

```json
{
  "Theme": "Midnight",
  "Tint": "#1E1B4B",
  "Text": "#E0E7FF",
  "Glass": "Frosted",
  "IdleOpacity": 0.35
}
```
