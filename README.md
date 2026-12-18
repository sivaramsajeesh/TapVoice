# TapVoice

**One comfortable movement can select a phrase.** TapVoice is a native Android prototype for people who can move against a nearby rigid surface and find precise touchscreen targeting difficult. Use a favourite phrase, follow spoken or visual choices, or teach a rhythm. Touch remains available throughout everyday use.

## TapVoice 2.1 RC4

[Download the signed ARM64 APK](https://github.com/sivaramsajeesh/TapVoice/releases/download/v2.1.0-rc.4/TapVoice.apk) · [Two-phone setup, demo and test sheet](docs/Independent-2.1.md)

Choose **Settings → Mode → Start a conversation**. Once listening, move once to open a spoken menu, or teach a shortcut for a topic, word or board phrase. Choose after the tone. Nothing goes to Care until you confirm the preview. Built-in choices work without Qwen. Update both phones to 2.1 for Care.

### Build a sentence with a saved rhythm

In **Start a conversation**, a board phrase opens a draft. Try **I need a break → Add a detail → Short**. For a different meaning, go to **Speak → Listening tools** while listening in the foreground. Choose **I need a break · Change shortcut → Word · Water**. This moves the saved rhythm without changing the phrase board or replacing an existing assignment. Use **My rhythms** for direct phrase shortcuts.

Use the rhythm only to begin. After each spoken choice, tap once after the tone to select it. Wait through the preview and tap once more to confirm. **Withdraw message** is available after sending. Once withdrawal is confirmed, the phone announces it and returns to quiet standby.

### Hear the highlighted phrase and stop with four taps

In **Settings → Mode → Visual scan**, leave **Speech** and **Read highlighted phrases** on. Use **Test local voice** to check the selected language. Each highlight stays on the phrase while it is spoken. The short tone signals the response window. Move once for a preview and again after its tone to confirm. Turn off Read highlighted phrases for a quiet visual scan with speech on confirmation.

With **Four-tap mic switch** enabled and a motion-capable profile, wait for a tone, then tap four times about 300 ms apart to stop. During single-selection scans, the first movement waits roughly half a second for another. Two or three rapid movements are ignored. The fourth stops the mic and discards the unfinished selection. Learned shortcut and two/three-tap modes keep their own grouping outside menus. The switch is for visible Speak sessions. For a locked session use Stop listening in the conversation menu or Stop in the notification.

### Answer a caregiver without touching the screen

On the speaker phone, check **Settings → Offline conversation → Read caregiver questions aloud**. This defaults to On when no preference has been saved. Use **Test local voice** and install an offline voice matching the question and the reply language. Anyone within earshot can hear the question. Turn the setting off for private, manual review.

With Speak listening, the caregiver chooses **Ask a question**. The speaker phone announces the question before preparing suggestions. Wait for the desired answer and the short tone. Move once to preview and once after the next tone to confirm. Wait to cancel, or choose **Hear the question again** to repeat. This works without Qwen and in an explicitly started screen-off listening session. With the mic off, the latest question waits for listening to resume. Existing drafts can be finished first. A replacement question cancels the previous question's unconfirmed reply.

## Previous release · TapVoice 2.0 RC1

[Download 2.0 for 64-bit ARM Android](https://github.com/sivaramsajeesh/TapVoice/releases/download/v2.0.0-rc.1/TapVoice.apk) · [Model setup and phone tests](docs/Conversation-2.0.md)

Ask a question from the caregiver phone, explore suggested replies and confirm a choice by touch or a trained movement. Try **Speak → Conversation → Try a practice question** on one phone. Install the optional 397 MB model under **Settings → Offline conversation → Model options**. Both phones need 2.0 for Care.

<p><img src="docs/conversation-menu.png" width="30%" alt="Conversation menu"> <img src="docs/conversation.png" width="30%" alt="Offline reply choices"> <img src="docs/compose.png" width="30%" alt="Sentence builder"></p>

[Stable 1.4 APK](https://github.com/sivaramsajeesh/TapVoice/releases/latest/download/TapVoice.apk) · [Releases](https://github.com/sivaramsajeesh/TapVoice/releases) · [Field testing](docs/Field-test.txt)

Android 8.0 and newer. This is a development-signed prototype. The microphone is optional for touch use.

<p><img src="docs/board.png" width="30%" alt="TapVoice phrase board"> <img src="docs/lab.png" width="30%" alt="Sensor comparison lab"> <img src="docs/settings.png" width="30%" alt="Language and scanning preferences"></p>

## Test version 1.5.2 · Care and hands-free microphone

[Install the 1.5.2 test APK on both phones](https://github.com/sivaramsajeesh/TapVoice/releases/download/v1.5.2-rc.1/TapVoice.apk). This update changes the Bluetooth handshake. The 1.5 Windows viewer and Wi-Fi pairing format remain compatible.

- **Bluetooth** — Pair in Android Settings first. On B, open Care → Bluetooth → Receive on this phone. Wait for Bluetooth ready. On A choose B and enter the five digits, including any leading zero. The one-use code expires after three minutes. After a mismatch choose Receive again. The code checks the connection over an encrypted bonded Bluetooth socket. A separate random 256-bit secret supplies the session key material. Manual Wi-Fi still uses the longer key or QR.
- **Caregiver speech** — The caregiver still selects “On my way”. The patient hears “Your caregiver is on the way.” All four replies identify the caregiver in English, Hindi, Malayalam and Tamil. Install a local voice for the selected language. Delivery alone never means a person has replied.
- **Four-tap mic switch** — A helper must grant microphone permission and train a surface with distinct motion first. Enable the switch in Settings. Leave the phone flat and unlocked on Speak. Look for Motion standby. Four evenly spaced taps about 300 ms apart followed by a pause start the microphone. Wait for the room check. Repeat four taps during a quiet listening gap to stop. In standby only the accelerometer detects the switch. A visible screen is required. Training, other tabs, Control, speech and background sessions suspend the switch. It reserves four rapid taps and can briefly delay ordinary inputs. Use a different phrase rhythm. Other people or vibrations on the surface may trigger it. Turn the setting off to disable wake-up. A screen kept awake uses battery.

For testing, disconnect Care and disable Quick Send first. Check five start/stop cycles, unequal groups of 1–3 and 5 taps, ordinary phrase selection, nearby typing and five minutes of idle time. Verify the Android mic indicator clears on stop. Then pair and test acknowledgement in both foreground and screen-off sessions. Use a backup communication method and avoid emergency use.

## Version 1.5.1 · Personal rhythms

[Download the rhythm update](https://github.com/sivaramsajeesh/TapVoice/releases/download/v1.5.1-rc.1/TapVoice.apk). This update works with the 1.5 desktop viewer. The stable APK is still 1.4.

For a two-tap request, choose Care needs, start listening and open **Listening tools → Teach a rhythm → I need water → 2 taps**. Wait for Ready. Tap once and look for **1 of 2 taps**. Tap again after about half a second. The example counter advances immediately. Wait for Ready before each new pair. Complete three pairs. My rhythms activates automatically. With Quick Send off, perform one pair, wait for the preview to finish, then repeat the pair to confirm.

Only one two-tap phrase can be saved per board, language, movement and surface. If another phrase already uses two taps, choose three or more. The motion and sound checks still apply to every tap.

## Version 1.5 resources

[Android APK](https://github.com/sivaramsajeesh/TapVoice/releases/download/v1.5.0-rc.1/TapVoice.apk) · [Windows x64 viewer](https://github.com/sivaramsajeesh/TapVoice/releases/download/v1.5.0-rc.1/TapVoice-Companion.zip) · [Setup, changes, test targets and Round 2 demo](docs/Testing-1.5.md)

Choose **Speak** for local communication. Add **Care** for a paired caregiver. Disconnect Care before opening **Speak → Listening tools → Control** for a foreground timer or presentation. Quick Send is off by default. Turn it on only after checking your movement and false triggers. For routine communication only.

<p><img src="docs/care.png" width="30%" alt="Care pairing"> <img src="docs/control.png" width="30%" alt="Offline timer and slide pairing"></p>

## Try a request without scanning

Install the update on both phones. Use 1.5 on both phones for these instructions. Local communication still works without pairing. Existing phrase edits and rhythms open under Everyday.

Choose **Settings → Board → Care needs**, choose **Mode → Pinned phrase**, and select a frequent request such as “I need water”. On Speak, set up a movement, then make it once for a preview. Wait for the voice to finish and move again to confirm. To cancel, wait without repeating. Settings offers 5, 8, 12 and 20 second confirmation windows.

Everyday, Care needs and Classroom each have six editable phrases in English, Hindi, Malayalam and Tamil. The navigation and setup instructions are in English. Local speech availability depends on installed voices. Each board and language has separate edits, pinned choices and rhythms.

## First session

1. Choose a surface and comfortable movement on Speak. The labels select separate models. The app learns from examples and does not infer a body part or identify the person. Version 1.2 profiles open under Fingertip.
2. Choose Start setup. Keep the phone flat. Make three consistent movements, then one off-table sound when prompted. For more examples select Settings → Setup → Full and retrain with five movements and three distractions. Use a saved profile only in its original placement.
3. In Test lab, run at least five intended trials and five distractions per movement. Movement comparison ranks the hit rate minus the false acceptance rate for that surface and input mode. It pools sessions. This exploratory comparison cannot measure comfort. The CSV now includes movement and training count. Previous rows retain blank new fields.
4. Under Settings, test an installed offline voice. Choose Eyes-free scan. Listen to each option, wait about half a second after the desired phrase finishes, move once, then repeat after the spoken preview. Waiting cancels. Visual scan, two or three taps and the touch board remain available.
5. While listening, scroll below the board to Listening tools → Teach a rhythm. Pick a phrase and a tap count. Teach three examples of 2–6 movements spaced 0.25–2.5 seconds apart. Wait for Ready between examples. Normalised interval comparisons tolerate speed variation and reject ambiguous matches. Repeat the rhythm to confirm. Patterns are saved by movement, surface, language and tile. Editing a tile changes what that rhythm says.
6. Try Control → Turn story pages to compare one movement with a large touch target. No requests are sent by this activity.

## Two-phone caregiver test

1. On trusted Wi-Fi, open **Care → Receive requests** on the caregiver phone. Keep the receiver screen open until connected. Pairing details expire after three minutes. Do not publish the pairing code.
2. On the sender, select **Care → Scan caregiver QR** and confirm the destination. Camera permission is optional. If needed, use **Enter details manually** with the displayed address including its port and the 20-character key. Guest network isolation, VPNs or firewalls may block the assigned port.
3. Confirm a phrase. **Delivered** means the receiving app accepted the message. A person must explicitly choose one of four replies. The sender displays the reply in the board language and can read it aloud on Speak. **Reply delivered** confirms receipt by the sender app.
4. Try **Withdraw request** while a reply is pending. Wait for confirmation. If the receiver already replied, that reply takes precedence. Only one request may be outstanding. Other confirmed phrases stay local while waiting.
5. If a reply has not arrived in 30 seconds, check directly. Enable background receiving to lock the receiver. Changing tabs ends receiving. Reconnect after a disconnection. Always use another channel for urgent needs.

## Guided field check

On Test lab while listening, choose **Start 10 trials**. Wait for each action window. Perform one movement, clap, spoken sound or distant knock as prompted. The app presents five intended movements and five distractions in a fixed sequence. The run summary shows detections, false accepts, latency and the effect of motion filtering. A completed trial remains recorded even if the sequence is stopped. Export the CSV and filter by run_id. The general surface totals pool older sessions. A prompted trial does not establish what the person actually did. Check compliance separately.

<p><img src="docs/care.png" width="32%" alt="Caregiver pairing"> <img src="docs/story.png" width="32%" alt="Single movement story activity"></p>

## Screen-off sessions

Choose a nonvisual mode and enable an installed voice. On Speak, start listening, then scroll to Listening tools → Listen with screen off. Allow notifications, resume if prompted, and press the control again. Confirm and verify the ongoing notification before locking. Use its Stop action to end capture. The opt-in microphone service uses a partial wake lock for up to 30 minutes. Leaving Speak ends background mode. Process termination, manufacturer power management and sensor availability can interrupt listening. There is no automatic restart.

## How recognition works

- Capture reads mono PCM at 16 kHz in 10 ms frames. A rolling noise estimate gates short impacts. Each detected onset yields a 120 ms feature window. The microphone and accelerometer share an elapsed-realtime clock for approximate alignment.
- Detector measures zero crossings, waveform differences, energy decay, peak magnitude, peak timing early energy and the energy fraction from a 350 Hz low-pass filter. A two-neighbour distance score with a per-calibration threshold and nearest-distraction margin rejects ambiguous events. Leave-one-out checks reject inconsistent training sets. No downloaded model or cloud service is required.
- The motion threshold uses the weakest quick or second-weakest full tap and strongest background peak, bounded below by a noise margin and a 0.004 m/s² floor. It measures changes between successive acceleration vectors. If all three quick or at least four of five full movements reach the threshold, automatic mode checks peak acceleration change near the acoustic onset. Loss of paired motion pauses recognition. A knock from another person on the same surface can still pass.
- Choice uses the phrase highlighted at estimated onset, normally requires confirmation, rejects stale events and lets previews expire. Listening is gated during speech and briefly after touchscreen contact.
- Test lab scores the same paired trial twice. The microphone-only reference uses the same features with the motion condition removed. The exported CSV preserves both decisions. See [field protocol](docs/Field-test.txt).

## Build and test

Android 8.0 or later, min SDK 26, compile and target SDK 35. Native Java and Android framework widgets. No embedded browser. QR generation and scanning use [ZXing Core 3.5.3](https://central.sonatype.com/artifact/com.google.zxing/core/3.5.3) with its [bundled licence](app/src/main/res/raw/zxing_license.txt). The standalone build checks the library SHA-256 before use.

Open this folder in Android Studio with JDK 17, SDK Platform 35 and Build Tools 35.0.0. Use the bundled Gradle 8.10.2 wrapper and Android Gradle Plugin 8.8.2. The first Gradle sync requires internet access.

    gradlew.bat :app:assembleDebug :app:testDebugUnitTest

On macOS or Linux use sh gradlew :app:assembleDebug :app:testDebugUnitTest. The debug APK is under app/build/outputs/apk/debug. Alternatively, on Windows with JAVA_HOME and ANDROID_HOME set, use the direct SDK build in Build-Prototype.ps1. Each developer machine signs its own test APK. Different keys require uninstalling the previous build first, which erases saved data. Export trials before doing so.

The supplied prototype APK was built directly with JDK 17 and Android SDK tools, then zip-aligned and signed with a local development key. The signing key is excluded from this project. The Gradle build itself has not been run here. The tests were run with JUnit 4.13.2 and Robolectric 4.14.1 using Android 14 and 15 runtimes. Screenshots are Android test renders.

## Validation status

Core tests include offline QR decoding, a real localhost socket exchange, withdrawal, stale reply handling and wrong-key rejection. Robolectric tests run on Android 14 and 15 runtimes with injected data. These checks do not establish physical sensor accuracy, actual speech quality, lock-screen operation or two-phone Wi-Fi reliability.

The optional [CareSoak harness](tools/CareSoak.java) runs synthetic requests on loopback. With JDK 17, from the repository root:

    javac -encoding UTF-8 -d build/soak app/src/main/java/in/tapvoice/app/CareLink.java tools/CareSoak.java
    java -cp build/soak in.tapvoice.app.CareSoak 120 5

The arguments are duration and interval in seconds. One extended desktop run completed 390 replies and 97 withdrawals over five sessions. A long gap in the log prevents an uninterrupted duration claim. These results describe protocol behaviour only.

## Privacy and appropriate use

The optional QR scanner uses CAMERA while the scan view is open. Preview frames are decoded locally and discarded. RECORD_AUDIO supports local recognition. Audio is never saved. Calibration features, timing templates, phrases and trial rows stay in app storage unless a user exports trials, saves a plaintext settings backup or sends phrases to a paired receiver. INTERNET enables direct local sockets and the optional model download from Hugging Face. There is no cloud backend. The session uses an ephemeral random pairing secret, fresh challenges and directional AES-GCM keys. The protocol has not had an independent security audit. A short event history is held in memory. Foreground service, microphone service, notification and wake lock permissions support optional screen-off sessions. Bluetooth Connect supports previously bonded devices. Connected-device service and network-state permissions support background receiving. The app does not change Wi-Fi settings. Vibration supports optional feedback and alerts.

This is experimental partner-assisted communication. It requires a repeatable movement for surface input. A nearby person knocking on the same surface can cause mistakes. Keep another communication method available. It is unsuitable for emergencies or consent decisions.

## Related work and dependencies

[Android Switch Access](https://support.google.com/accessibility/android/answer/6301490?hl=en) provides scanning. [Scratch Input](https://www.chrisharrison.net/projects/scratchinput/Harrison_122.pdf) explores input on surfaces. [Knocker](https://dsp.inha.ac.kr/pdfs/IMWUT19_Knocker.pdf) explores joint acoustic and motion sensing. TapVoice applies personalised discrimination, an optional motion check and confirmation to everyday communication.

Build tooling includes the [Gradle wrapper](https://github.com/gradle/gradle/tree/v8.10.2) under its [included licence](gradle/LICENSE.txt). Tests use [JUnit](https://github.com/junit-team/junit4) and [Robolectric](https://github.com/robolectric/robolectric). These test libraries are not bundled into the APK.


