<div align="center">

<img src="app/src/main/res/drawable-nodpi/nomi_face_happy.webp" width="120" alt="Nomi, a small cloud with a happy face" />

# Nomi

**A little cloud that floats on your Android screen and eats your thoughts before they slip away.**

Tap Nomi to see everything you told it. Shake it to type, or hold it and just say it. Built for one hand. No account, no internet, no ads.

[![Build](https://github.com/HarshAggarwal18/Nomi/actions/workflows/android.yml/badge.svg)](https://github.com/HarshAggarwal18/Nomi/actions/workflows/android.yml)
[![License: MIT](https://img.shields.io/badge/License-MIT-yellow.svg)](LICENSE)
![Android 8+](https://img.shields.io/badge/Android-8.0%2B-3DDC84)

</div>

<table>
  <tr>
    <td align="center"><img src="app/src/test/screenshots/01_list_simple.png" width="240" alt="Simple list with a locked private row" /><br/><b>Tap: your list</b></td>
    <td align="center"><img src="app/src/test/screenshots/04_typing.png" width="240" alt="Typing box at the bottom" /><br/><b>Shake: type</b></td>
    <td align="center"><img src="app/src/test/screenshots/10_voice_listening.png" width="240" alt="Nomi listening" /><br/><b>Hold: talk</b></td>
  </tr>
  <tr>
    <td align="center"><img src="app/src/test/screenshots/02_list_detailed.png" width="240" alt="Detailed list" /><br/><b>Pinch: Detailed</b></td>
    <td align="center"><img src="app/src/test/screenshots/11_voice_saved.png" width="240" alt="A spoken task, saved" /><br/><b>Let go: saved</b></td>
    <td align="center"><img src="app/src/test/screenshots/08_item.png" width="240" alt="One thought in full" /><br/><b>Every action at the bottom</b></td>
  </tr>
</table>

> These pictures are drawn from the real app code by the screenshot tests, so they always match what the code does.

## Why Nomi?

Most note apps make you leave what you're doing: unlock, find the app, wait, type. Nomi is already on screen.

- **Catch a thought in one gesture.** Shake the bubble and type, or hold it and talk. Nomi guesses what kind of thought it is (call, study, shopping…) and spots times like "tomorrow 9am".
- **One hand is enough.** The panel rises from the bottom, Nomi never jumps to the top of the screen, and everything you use often sits within thumb reach: the typing box, send, the view switch, close. Pick left or right hand and the ticks and send button move to that side.
- **Private thoughts.** Tap the lock while typing. The thought shows as a locked row (you can see something is there, not what) until you unlock with your fingerprint, face or screen lock.
- **Nothing you type is lost.** Unfinished words are kept as a draft. Deleted thoughts wait 30 days in Recently deleted. Every save and delete can be undone.
- **Nomi's face tells you how you're doing** without opening anything: happy, worried when something is overdue, full when you've cleared the day.
- **Two views of the same list.** *Simple* shows just your words, in full. *Detailed* groups them into Overdue, Today and Later. Pinch to switch.
- **Light on battery.** See below.
- **Private by design.** The app has no internet permission at all.

## Gestures

| On the bubble | What happens |
|---|---|
| Tap | Open your list (or start typing, if you choose that in settings) |
| Shake | Start typing |
| Hold and talk, then let go | Save what you said as a task, with any time you mentioned as its reminder |
| Drag | Move Nomi; it snaps to the nearest edge |
| Drag onto ✕ | Hide Nomi. Turn "Float on screen" back on in the app |

| In the panel | What happens |
|---|---|
| Swipe a row right | Tick it off |
| Swipe a row left | Delete it (with Undo) |
| Swipe the panel down, or tap above it | Close it |
| Drag the top of the panel up | Make it taller |
| Spread two fingers / pinch | Switch to Detailed / Simple |
| Tap a locked row | Unlock private thoughts until the panel closes |
| Tap a thought | See it in full; every action is at the bottom |

With TalkBack on, the bubble offers "Talk to Nomi" and "Type a thought" actions, and every row offers "Mark done" and "Delete", so nothing depends on shaking, holding or swiping.

## Battery

A floating app can drain a phone if it is careless. Nomi is built to stay quiet:

- **Resting Nomi is a still picture.** Nothing redraws while it sits at the edge.
- **Animations play once and stop.** They only happen when something happens (you save a thought, a reminder is due), and the *How Nomi moves* setting can turn them down to Calm or off with Still.
- **Battery saver and "Remove animations" are respected** automatically.
- **No polling.** Reminders use Android's alarm system, so Nomi does nothing in the background until one is due.

Some phone makers (Xiaomi, Oppo, Vivo, Realme, Samsung and others) stop floating apps anyway. The app links to [dontkillmyapp.com](https://dontkillmyapp.com/) for phone-specific steps.

## Install

Nomi is early (v0.1) and not on the Play Store yet.

1. Download **Nomi-v….apk** from the latest [release](https://github.com/HarshAggarwal18/Nomi/releases/latest).
2. Open it on your phone and allow "Install unknown apps" for your browser or file manager when asked.
3. Open Nomi and follow the three welcome steps. Only "Float over other apps" is required.

Want the newest unreleased build? Every [Build run](https://github.com/HarshAggarwal18/Nomi/actions/workflows/android.yml) on `main` has a **nomi-debug-apk** download.

## Build from source

You need JDK 21 and the Android SDK. Android Studio includes both.

```bash
./gradlew assembleDebug
```

The APK lands in `app/build/outputs/apk/debug/`.

## Tests

```bash
./gradlew test
```

- **`core/`** is plain Kotlin with no Android dependency: grouping, flavour guessing, time parsing ("fri 5pm", "in 2 hours"), shake detection and edge snapping. These are fast JVM tests.
- **`app/src/test/ScreensTest.kt`** draws every main screen with Robolectric and Roborazzi. After changing UI, refresh the pictures with `./gradlew recordRoborazziDebug` and check the diff, or compare against the saved ones with `./gradlew verifyRoborazziDebug`.

GitHub Actions runs the tests, Android lint and the APK build on every push.

## Releasing

1. Raise `versionCode` and `versionName` in `app/build.gradle.kts`, and add a `## 0.2.0 (date)` section to [CHANGELOG.md](CHANGELOG.md).
2. Push to `main`.
3. The [Release workflow](.github/workflows/release.yml) sees there is no release for that version yet. It runs the tests, builds a shrunk release APK, creates the tag (for example `v0.2.0`) and publishes the release with the changelog notes and a SHA-256 checksum. You can also start it from the Actions tab.

Releases are signed with the key in the repository secrets `NOMI_KEYSTORE_BASE64`, `NOMI_KEYSTORE_PASSWORD`, `NOMI_KEY_ALIAS` and `NOMI_KEY_PASSWORD`. Without them, the workflow signs with a temporary key and marks the release as a test build. Keep the keystore file and passwords private and backed up: Android only installs an update if it is signed with the same key.

## How it's built

| Part | Where | Notes |
|---|---|---|
| Rules and logic | `core/` | Pure Kotlin, unit tested |
| Floating bubble | `app/.../bubble/` | A View in a foreground service, drawn with `TYPE_APPLICATION_OVERLAY` |
| Panel: list, typing, talking, detail | `app/.../panel/` | Jetpack Compose bottom sheet in a see-through activity |
| Private thoughts | `panel/PrivateLock.kt` | AndroidX Biometric: fingerprint, face or the screen lock |
| Talking | `panel/Voice.kt` | Android's `SpeechRecognizer`; the words are parsed in `core/SpokenThought.kt` |
| Storage | `app/.../data/` | Room (SQLite) for thoughts, SharedPreferences for settings and the draft |
| Reminders | `app/.../reminders/` | `AlarmManager` plus a notification with Done and Snooze |
| Welcome and settings | `app/.../main/` | Compose |

Kotlin, coroutines and AndroidX (Compose with Material 3, Room, Activity, Lifecycle). No analytics, ads or tracking libraries.

## Roadmap

- [x] v0.1: bubble, tap for list, shake to add, Simple and Detailed views, reminders, drafts, undo
- [x] v0.2: one-hand panel from the bottom, swipe rows, private thoughts with fingerprint, hold to talk
- [ ] Real-device testing across phone brands
- [ ] Quiet hours (Nomi sleeps at night)
- [ ] Hide during full-screen games and videos
- [ ] Recently deleted screen inside the panel
- [ ] Home-screen widget
- [ ] Play Store / F-Droid release

Ideas and bug reports are welcome in [Issues](https://github.com/HarshAggarwal18/Nomi/issues).

## Privacy

Nomi stores everything in the app's private storage on your phone. The app has no internet permission, so it cannot send anything anywhere. If you have Android's own device backup turned on, your phone may include Nomi's data in that backup.

**Private thoughts** are hidden, not encrypted. The words are kept in the same private storage as everything else, which other apps cannot read. Nomi hides them from anyone using or looking at your unlocked phone: in the list, in reminders (which say only "a private reminder") and in the "Saved" message. Unlocking uses Android's own fingerprint, face or screen-lock check; Nomi never sees your fingerprint or PIN. If the phone has no screen lock, private thoughts cannot be locked, and Nomi says so.

**Talking to Nomi** uses your phone's speech service to turn speech into text. Nomi asks for the microphone the first time, listens only while you hold it (or until you stop talking) and keeps no recordings. On Android 12 and newer, Nomi uses the on-device recognizer when the phone has one. Otherwise the phone's default speech service is used; on many phones that is Google's, which may send the audio to Google. Typing always works without it.

## License

Code: [MIT](LICENSE). Fonts: Nunito and DM Sans under the [SIL Open Font License](app/src/main/assets/licenses).
