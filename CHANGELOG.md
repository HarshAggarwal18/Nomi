# Changelog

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
