# Pomodoro (Android)

A native Android Pomodoro timer: 25-minute focus sessions, 5-minute short breaks, and a 15-minute long break after every 4 sessions. It keeps running, ticking and ringing with the screen locked.

## Sounds
- A clock tick every second for the whole session, like a wall clock (or only the last 5, 3 or 1 minutes, or off); breaks tick too unless you turn it off
- A soft chime every 5 minutes (Off, 5 or 10)
- A triple bell when a focus session ends and a rising tune when a break ends
- Plays on the alarm stream, with its own volume slider and test buttons

## Using it
- Tap the tomato (or the Start button) to start or pause, in any mode.
- Tap the menu button at the top right to open Settings.
- The tabs only change what's on screen. Each mode keeps its own time, so peeking at a break never stops or resets a running focus session. Starting a different mode pauses the running one and keeps its time.
- Session progress and paused times are saved, so closing the app doesn't lose them. Settings > Reset sessions starts over from session 1.

## Home screen widget
A square 2x2 widget shows the mode, a live countdown and a Start/Pause button. Tap the widget to open the app.
Its look works like Salah Streak's: pick a background colour (Timer follows the session, red for focus and green for breaks), how solid it is, and Auto, Light or Dark text, in Settings > Home screen widget or from the sliders icon on the widget.

## Install on your phone (no computer needed)
Every push to `main` builds the app on GitHub Actions and posts it on this repository's Releases page.
1. On your Android phone, open the repository's **Releases** page and tap **Pomodoro.apk**.
2. Open the download. If asked, allow your browser to install apps, then tap Install.

## Install with Android Studio
1. Unzip and open the `Pomodoro` folder in Android Studio (File > Open). Let the Gradle sync finish.
2. On the phone, turn on Developer options and USB debugging, then connect it by USB.
3. Pick the phone in the device list and press Run. The app installs and opens.

To make an APK file instead: Build > Build App Bundle(s) / APK(s) > Build APK(s). Copy `app/build/outputs/apk/debug/app-debug.apk` to the phone, open it, and allow installs from that source when asked.

## On the phone
- Allow notifications when asked. The notification shows the live countdown with a progress bar and Start/Pause and Skip buttons. It stays in the panel while the app is open or in recent apps (clearing it brings it back) and goes away when you swipe the app out of recents.
- On Xiaomi, Oppo, Vivo, Realme or Samsung phones, tap "Allow running in the background" in Settings (or set the app's battery use to Unrestricted) so the phone doesn't stop the timer.

## How it works
- `Engine.java` holds the timer state and settings (saved between launches).
- `TimerService.java` is a foreground service. An audio thread streams sound continuously, which paces the timer and keeps it alive with the screen off.
- `Sounds.java` generates every sound in code; there are no audio files.
- `TomatoView.java` draws the tomato clock face; `MainActivity.java` builds the screen.

Package: `com.pomodoro.tomato`. Min Android 8.0 (API 26), target API 34. No third-party libraries.
