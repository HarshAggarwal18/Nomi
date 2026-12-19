# Changelog

## 0.3.0 (2026-12-19)

Big phones, Money, sharing, and updates that keep your data.

**Updates and your data**
- Releases are now signed with one permanent key, so from 0.3.0 on every update installs over the last one and keeps everything. 0.2.0 was signed with a temporary key, so this is the last time you have to uninstall first (which removes what you saved in 0.2.0).
- **Backup file.** Settings › Never lose a thought › Keep a backup file. Pick a folder (Documents, Drive…) and Nomi keeps one file there up to date. That folder survives uninstalling. After reinstalling, tap "I have a Nomi backup file" on the welcome screen, or Restore in settings. Restoring twice never adds anything twice. You choose whether private thoughts go in the file (it is plain text).
- Android's own device backup now includes the whole database, not just part of it.

**Money: who owes whom**
- Tap the wallet at the bottom of the list. Add "I gave" or "I got", a person, an amount, a date and a short note.
- Nomi sums it up: what you'll get and what you owe in total, and each person's balance with their history. "Settle up" clears a person in one tap, with Undo.
- Lock Money with your fingerprint, face or screen lock. Turning the lock off asks for your fingerprint first.

**Big phones and one hand**
- The big Nomi now sits on top of the panel. Tap it to close; hold it to fit the panel to your thumb: height, width and hand, with a thumb-reach guide.
- Push Nomi into the edge of the screen and it docks, peeking with one eye. Tap to bring it back.

**Quick note**
- Shaking Nomi opens a small thinking note above the keyboard instead of the whole list. The arrow opens the full list, keeping your words.
- Share text from any app to Nomi and it lands in a note, saying which app it came from.

**Drag a task**
- Hold a task for a moment to pick it up. Drop it on the big Nomi to finish it (Nomi eats it), or drag it down onto Tonight, Tomorrow or Weekend to put it off. Both can be undone.
- Hold and let go without moving to pick tasks, then share them, mark them done or delete them together.

**Share with a friend**
- Picked thoughts are shared as a link. Opening it in Nomi shows them first; your friend chooses which to add. They are copies: nothing syncs back, and private thoughts can never be shared.
- Without Nomi, the link opens a small page that shows the list and links to the download. The thoughts travel inside the link after the "#", so no server ever receives them.

**Also**
- A "How to use" card in the app: one line per gesture.

**Known limits**
- Not yet tested on a real phone: docking, dragging, the Money lock and the backup folder were checked only by automated tests.
- Links open straight in Nomi only after you allow it once: Android settings › Apps › Nomi › Open by default › add the link. Until then, the web page offers "Open in Nomi".

## 0.2.0 (2026-12-19)

One-hand use, private thoughts and talking to Nomi.

**One hand**
- The panel now rises from the bottom of the screen. Nomi no longer jumps to the top when you tap it: it fades out where it is and comes back in the same place.
- The typing box is at the bottom, like a chat app: type and send, or tap the mic and talk. The view switch, settings and close sit under it.
- Swipe a row right to tick it, left to delete it (with Undo). Swipe the panel down, or tap above it, to close. Drag its top up for more room.
- Opening a thought shows every action at the bottom, with Done the biggest.
- Choose your hand. Ticks and the send button move to that side, and Nomi starts low on that edge.
- Choose what a tap on Nomi does: show the list, or start typing.
- Small vibrations when you save, tick and pass a swipe's point of no return.

**Private thoughts**
- Tap the lock beside the typing box, or "Private" on an open thought. A private thought shows as a locked row with dashes: you can see it is there, and when it is due, but not what it says.
- Tap a locked row, or the lock at the top, to unlock with your fingerprint, face or screen lock. They lock again when the panel closes.
- Reminders for private thoughts say only "a private reminder", and are hidden on the lock screen. A private draft only comes back after unlocking.
- Private means hidden, not encrypted. See Privacy in the README.

**Talk to Nomi**
- Hold Nomi and talk; let go to save. "Remind me to call mom tomorrow at 6" becomes the task "Call mom tomorrow at 6" with a reminder at 6 PM tomorrow. The result shows for a moment with Undo, Edit and Make private.
- Uses the phone's speech service. Nomi asks for the microphone the first time and keeps no recordings.

**Also**
- Shake now always opens typing; hold is for talking.
- Updating from 0.1 keeps your thoughts (checked by a test). Because 0.1.0 was signed with a temporary key, Android will ask you to uninstall it before installing 0.2.0, which removes what you saved in 0.1.0.

**Known limits**
- Still not tested on many real phones, including the fingerprint prompt and speech on different brands.
- Speech recognition quality and languages depend on the phone's speech service.

## 0.1.0 (2026-12-19)

The first test build of Nomi, the floating cloud that keeps your notes and tasks.

**What you can do**
- Tap Nomi to open your list; tap again to close it.
- Shake Nomi, or hold it for half a second, to add a thought.
- Switch between the Simple and Detailed list by pinching, or with the switch at the top.
- Tick tasks off, open one to see it in full, set a reminder, snooze it, edit or delete it.
- Nomi guesses a flavour (Call, Study, Shopping and more) and suggests a time from your words, like "tomorrow 9am".
- Unfinished text is kept as a draft. Saves and deletes can be undone, and deleted thoughts can be restored for 30 days from the app.
- Reminders arrive as notifications with Done and Snooze 15 min, and survive a restart.
- Drag Nomi onto ✕ to hide it.

**Battery**
- Nomi is a still picture while resting. Animations play once and stop, and follow the "How Nomi moves" setting and battery saver.

**Known limits**
- Not yet tested on many phones. Some brands (Xiaomi, Oppo, Vivo, Realme, Samsung) may stop Nomi in the background; the app links to phone-specific steps.
- Needs Android 8.0 or newer.
