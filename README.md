<p align="center">
  <img src="assets/glance.png" width="96" alt="Glance icon">
</p>

<h1 align="center">Glance</h1>

<p align="center">
  A tiny floating Google Calendar widget for Windows 11 and Android.<br>
  What you should be doing <b>now</b>, what's <b>next</b>, and the rest of your week on hover.
</p>

<p align="center">
  <a href="https://github.com/BosTheCoder/glance/releases/latest"><img src="https://img.shields.io/github/v/release/BosTheCoder/glance?label=download" alt="Latest release"></a>
  <a href="https://github.com/BosTheCoder/glance/actions/workflows/build.yml"><img src="https://github.com/BosTheCoder/glance/actions/workflows/build.yml/badge.svg" alt="Build"></a>
  <img src="https://img.shields.io/badge/.NET-8-512BD4" alt=".NET 8">
  <img src="https://img.shields.io/badge/Windows-11-0078D4" alt="Windows 11">
  <a href="LICENSE"><img src="https://img.shields.io/github/license/BosTheCoder/glance" alt="MIT licence"></a>
</p>

<p align="center">
  <img src="docs/images/hero.png" alt="Glance collapsed and expanded" width="620">
</p>

## Features

- **Now and next at a glance.** A card for the current event with a time-left bar (hover it for when it started and how long it has been going), plus the next event and a countdown.
- **All-day events as chips** under the clock (weather, birthdays, trips with "day 2/5"), visible without hovering.
- **Sleek alerts inside the widget**, not Windows toasts: amber when things are about to change, a green ▶ banner when an event starts, and a blue 🔔 banner for the event's own Google reminders. See [Alerts](#alerts).
- **Hover to expand** into a scrollable agenda for the days ahead. When you move away it shrinks back and the scroll resets.
- **Throw it to the side or the top** to get it out of the way. It glides to that screen edge as a slim strip that still shows what's on, the time left and what's next. Click it to bring it back.
- **Every upcoming event shows how long it lasts**, so you can plan around it.
- **Travel times.** A "Travel: …" event shows when to leave. Expanded, it lists the next public transport options from TfL, and clicking one opens the trip in Citymapper. See [docs/travel.md](docs/travel.md).
- **Focus time from TickTick.** Optional: a chip under the clock shows how long you've focused today, this week or last week (click to switch; it goes back to today after 5 minutes), and hovering lists the time per task. Right-click → **TickTick focus time**.
- **Full screen.** Right-click → **View → Full screen** fills the screen behind all your windows, like a live wallpaper, with a big clock. On Android, **Settings → Full screen** keeps the screen on, and Glance can be the phone's screen saver while it charges (Settings → Display → Screen saver).
- **Fades when idle.** It's see-through while you work and turns solid when you hover it.
- **Acrylic glass** in 7 themes, three glass strengths and any custom colour.
- **Drag to move, drag the corner to resize.** It can be pinned on top and it remembers where you put it.
- **You pick the calendars**, and changes you make in Google show up within a minute.
- **Portable.** One `.exe` and nothing to install. Its settings live in a JSON file next to it.

## Install

1. Download **`Glance.exe`** from the [latest release](https://github.com/BosTheCoder/glance/releases/latest). It needs the [.NET 8 Desktop Runtime](https://dotnet.microsoft.com/download/dotnet/8.0). If you don't want to install that, use `Glance-standalone.exe` instead (≈70 MB, no runtime needed).
2. Put it in a folder of its own, for example `C:\Apps\Glance\`.
3. Run it. Your browser opens for Google sign-in, and after that the widget fills in. Glance asks to read your calendars, nothing more. Google warns that it hasn't verified the app: click **Advanced**, then **Go to …**. To use your own Google project instead, see **[docs/google-setup.md](docs/google-setup.md)**.

Want to try it without Google first? Run `Glance.exe --demo`.

**Updating:** right-click → **Check for updates**. When there's a new release, the widget also says so and one click installs it. On Android it's under **Settings → Check for updates**.

### Android

Download **`Glance.apk`** from the same release. It floats over your apps as a small pill, tucks against the screen edge when you're not using it, and uses the calendars your phone already syncs, so there's no Google setup. See **[docs/android.md](docs/android.md)**.

## Using it

| Do this | To |
| --- | --- |
| Hover | Expand the agenda and make the widget solid. Right-click → **View → Full** keeps it expanded all the time |
| Click an event in the expanded view | Open it in Google Calendar. Clicks only count once it has finished expanding, so a click as you arrive can't open one by accident. On Android, tap an event in the open card |
| Drag anywhere | Move it |
| Throw it sideways or up, or push it mostly off an edge | Dock it to that edge as a strip (the top is Windows only). Click the strip to bring it back, or drag it along the edge |
| Drag the bottom-right corner | Resize the width, and the list height while expanded |
| Drag the small dashed corner (shows while expanded) | Resize what stays when you're not hovering: its width (narrower or wider), and how many Up next rows it shows. On Android, pinch the pill |
| Click **Earlier** next to the pin (shows while hovering) | See what you already had today, in case you missed something. It closes again when you move away |
| Click the pin | Keep it on top of other windows |
| <kbd>Win</kbd>+<kbd>Shift</kbd>+<kbd>G</kbd> | Hide or show it from anywhere (change it in the menu). Running `Glance.exe` again also brings it back |
| Right-click → **Pause** | Hide it and mute every alert for 10 or 30 min, 1, 2, 4 or 8 hours (a nap, a meeting, heads-down work). Alerts due meanwhile are dropped, not saved up. It comes back by itself; the shortcut or running `Glance.exe` again ends the pause early. Each device pauses on its own |
| Right-click | Open settings: calendars, theme, glass, idle opacity, text size, how many events, how far ahead, 12/24h, refresh rate, taskbar, start with Windows, hide/show shortcut |

<p align="center"><img src="docs/images/themes.png" alt="Themes" width="720"></p>

## Alerts

<img align="right" src="docs/images/alerts.png" width="300" alt="Alert states">

| Colour | Means | Goes away |
| --- | --- | --- |
| **Amber 🕒 Next: …** | What you're doing changes within 5 min: the next event starts, or the current one ends. It pulses once and chimes | When the change happens, or click it |
| **Green ▶ Now: …** | An event just started. Shown large, so the widget grows to catch your eye | Once you've hovered the widget |
| **Blue 🔔** | One of the event's own reminders (the popup reminders you set in Google Calendar). Also large, in a softer tint than a start | Click it, or when the event starts |

While an alert is showing, the widget stays fully visible. If it was hidden, it comes back. Heads-ups and reminders play the Windows notification sound and give the widget a quick shake. You can choose which alerts do either, or turn them off. Everything is under right-click → **Alerts**, including **Preview alerts** so you can see them.

**The big alert.** When an event starts, or one of its reminders is due, a page also opens in the middle of the screen (40% of its width by default; right-click → **Alerts → Big alert**): black and green for a start, a calmer blue for a reminder. It doesn't take the keyboard, so typing carries on, and it closes itself when the event ends. Its buttons:

- **Start now** (the big button for a start) and **Dismiss** (the big button for a reminder) close the page.
- **Snooze 2m / 5m / 10m / 15m** closes it and brings the alert back that much later. Your calendar isn't touched, so moving an event stays yours to do. It doesn't come back if the event has ended, moved or been deleted by then, or, for a reminder, once the event has started.
- **Open event** opens it in Google Calendar. No button on the page changes your calendar.

Answering on Windows closes the same alert on the phone and the other way round (over ntfy.sh, with no titles sent; see [docs/android.md](docs/android.md#on-both-devices)).

**Alarms from other apps.** Your other apps can raise an alarm through Glance, and it's always listening while Glance runs. An urgent alarm opens the alert page in amber and a critical one in red, each with **Open** and **Dismiss**. Answering it on one device closes it on the other. The contract (an ntfy topic that carries only a tailnet URL) is in [docs/android.md](docs/android.md#alarms-from-other-apps).

Click an event that's on now or coming up to get the same page for it. Earlier events still open in Google Calendar. If you signed in before 1.20, Glance could only read your calendar: the first change asks you to sign in again.

<br clear="right">

Every option is also in `glance.json`, and edits to it apply live. See **[docs/settings.md](docs/settings.md)** for the full list, including custom colours.

## Develop

```powershell
git clone https://github.com/BosTheCoder/glance && cd glance
dotnet run -- --demo          # fake events, no Google account needed
```

To build on Linux or WSL, and for the code layout and release process, see **[docs/development.md](docs/development.md)**.

## Privacy

Glance asks to read your calendars (`calendar.readonly`) and talks only to Google. It never changes an event. Your refresh token stays on your machine, encrypted with Windows DPAPI for your user account.

## Licence

[MIT](LICENSE)
