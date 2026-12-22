# LCD Home

An Android home screen that looks like one old green LCD. Home, calls, notifications, quick tiles and a lock screen panel share the same style. No root.

![Home, notifications, in call, insights and the lock screen panel](docs/screens.png)

Plain Java. No libraries. No ads, no accounts, no tracking. The app is about 200 KB.

> **Beta.** Built for one phone, a Galaxy S23 Ultra on Android 17. It should run on Android 8 and newer, but other phones are not tested.

## What it does

- **Home:** date, clock, calendar, weather, screen time, and up to 20 apps. Pick the grid, the icon size and the weather size. Any app icon can turn into LCD dots.
  Music buttons show between Settings and Apps while music plays. Double tap an empty spot to lock the phone, if you turn it on.
- **Apps:** a plain list with search. Hold an app to rename it, hide it, change its icon, lock it, or open its shortcuts.
- **Calls:** keypad, recent calls, contacts, incoming and in-call screens, with buttons where your thumb expects them. Two SIMs, call waiting and merge work.
- **Notifications:** read, reply, dismiss, and copy login codes.
- **Quick tiles:** torch, rotation, ring mode and Quiet switch at once. Wi-Fi, data and Bluetooth open the phone's own page.
- **Lock screen:** a small LCD panel with the day, weather and next events. It is a lock picture, or a widget for Good Lock's LockStar.
- **Insights:** screen time, unlocks and longest break, by day, week and month.
- **App lock:** games, social media, video, music, shopping and food apps ask you to type a code first. Hold an app to turn its lock on or off.
- **Look:** four tints, dark, light or pure black, contrast, and three keyboard heights.

## Install

There are two versions, because Google Play Protect blocks tapped installs of apps that can read notifications.

Get both files from the [Releases page](https://github.com/PRasync/lcd-home/releases).

| File | How | Notifications |
|---|---|---|
| `LCD-Home-tap.apk` | Open it on the phone | No |
| `LCD-Home-usb.apk` | `adb install -r LCD-Home-usb.apk` | Yes |

Then:

1. Open LCD Home. Go to Settings > Permissions > Home app.
2. Allow only what you want from the rest of that list.
3. If a switch is greyed out, open app info, tap the three dots, then "Allow restricted settings".

To go back, open phone Settings > Apps > Choose default apps > Home app.

## Before you make it your phone app

- The built-in call recording, spam alerts and video calls stop. They belong to the phone's own app.
- If the call code crashes, later calls go to the phone's own call screen. Settings then shows "Resume".
- **Not tested:** emergency calls, Wi-Fi calling, car kits. Keep the phone's own app installed.

## What stays as it is

Without root, no app can replace the status bar, the app switcher, the power menu or the real lock screen.
The volume buttons and notification popups also stay as they are.

## Battery

LCD Home does nothing while another app is open.

- It never wakes a sleeping phone. The lock panel and the weather wait until the phone is awake anyway.
- It holds no wake locks. The ear sensor during a call is the only exception.
- It listens to battery, signal and torch changes only while it is on screen.
- It reads the calendar, calls and contacts only after they change, and only the new part of today's usage.
- Notifications that arrive while it is hidden are read later, in one go.
- With battery saver on, it skips fades and weather updates.
- Pure black turns pixels off on an AMOLED screen.

`desk/test.sh` fails if anyone adds code that wakes the phone. `desk/battery.sh` shows what the app costs on your phone.

## Permissions

Everything is off until you allow it.

| Permission | Used for |
|---|---|
| Internet | Weather from open-meteo.com for one fixed city. Nothing else goes online |
| Calendar | Events on Home and on the lock panel |
| Usage access | Screen time and unlocks. Stays on the phone |
| Calls and contacts | Only when LCD Home is your phone app |
| Notifications (usb version) | Shown on screen, with song names. Never stored or sent |
| Screen lock (device admin) | Only for double tap to lock. After it, Android asks for your PIN, not your fingerprint. Turn the double tap off before you uninstall |
| Location | Optional, only for the Wi-Fi name. Android hides the name without it |
| Change settings, Do not disturb | Brightness, rotation and the Quiet tile |

The weather city is Chennai. Change two numbers at the top of `Data.java` for yours.

## Build it

Ubuntu 24.04, no Android Studio needed:

```sh
sudo apt install aapt apksigner zipalign dalvik-exchange libandroid-23-java default-jdk
./build.sh tap
./build.sh full
```

The first build makes your own signing key, `lcd-home.keystore`. Keep it safe. Updates need the same key.
APKs you build yourself cannot update the ones from the Releases page, because the keys differ.

Android Studio also opens the project. Run `./build.sh tap` once first, because it makes the key.

## Test it

```sh
./desk/test.sh
```

This draws every page on the computer, plays taps, throws 56,000 random touches at it,
and runs the call, lock screen and notification logic against stand-in Android classes.

`desk/phone.py` walks through the app on an emulator. GitHub Actions runs it on Android 11 and 15.

## How it is put together

The screens are one drawing, made again for every frame. `Ui.java` never touches Android, so the same code runs on a computer.

| File | Job |
|---|---|
| `Ui.java`, `PhonePages.java`, `SettingsPages.java`, `LockPage.java` | The pages |
| `Nav.java`, `Pen.java` | Touch and saved choices. Drawing and text sizes |
| `Panel.java`, `LockArt.java` | The lock panel. Putting it on the phone |
| `Sys.java`, `Phone.java` | What the pages ask for. The Android answers |
| `CallCore.java`, `CallService.java` | Calls |
| `Dots.java`, `Words.java`, `Kinds.java` | App icons as dots. Login codes and the setup file. Which apps start locked |
| `Reader.java` | Tells a screen reader what is on the page |
| `NoteService.java` | Notifications. The tap version has an empty one |

## Credits

- The idea came from the SmarterPhone launcher. All icons and layouts here are drawn from scratch.
- Fonts: DM Mono, Silkscreen and Doto, under the SIL Open Font License. See `app/src/main/assets/FONT-LICENSES.txt`.
- Weather by [Open-Meteo](https://open-meteo.com/).
- Idea, design and phone testing by [PR](https://github.com/PRasync).

Not linked to any phone maker or to Google. All names belong to their owners.

## Licence

MIT. See `LICENSE`. The fonts keep their own licence.
