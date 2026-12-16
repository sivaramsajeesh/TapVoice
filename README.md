# TapVoice

**One repeatable movement, six phrases.** A native Android communication board for someone who can tap a nearby surface and follow a visual highlight but struggles with precise touchscreen control or speech.

[Download the Android APK](https://github.com/sivaramsajeesh/TapVoice/releases/latest/download/TapVoice.apk) · [Releases](https://github.com/sivaramsajeesh/TapVoice/releases) · [Field testing](docs/Field-test.txt)

Android 8.0 and newer. This is a development-signed prototype. The microphone is optional for touch use.

<p><img src="docs/board.png" width="30%" alt="TapVoice phrase board"> <img src="docs/lab.png" width="30%" alt="Sensor comparison lab"> <img src="docs/settings.png" width="30%" alt="Language and scanning preferences"></p>

## Version 1.3 · First session

1. Choose a surface and comfortable movement on Speak. The labels select separate models. The app learns from examples and does not infer a body part or identify the person. Version 1.2 profiles open under Fingertip.
2. Choose Start setup. Keep the phone flat. Make three consistent movements, then one off-table sound when prompted. For more examples select Settings → Setup → Full and retrain with five movements and three distractions. Use a saved profile only in its original placement.
3. In Test lab, run at least five intended trials and five distractions per movement. Movement comparison ranks the hit rate minus the false acceptance rate for that surface and input mode. It pools sessions. This exploratory comparison cannot measure comfort. The CSV now includes movement and training count. Previous rows retain blank new fields.
4. Under Settings, test an installed offline voice. Choose Eyes-free scan. Listen to each option, wait about half a second after the desired phrase finishes, move once, then repeat after the spoken preview. Waiting cancels. Visual scan, two or three taps and the touch board remain available.
5. While listening, scroll below the board to Listening tools → Teach a rhythm. Pick a phrase and teach three examples of 2–6 movements spaced 0.25–1 second apart. Leave at least 1.2 seconds between groups. Normalised interval comparisons tolerate speed variation and reject ambiguous matches. Repeat the rhythm to confirm. Patterns are saved by movement, surface, language and tile. Editing a tile changes what that rhythm says.
6. Try Control → Turn story pages to compare one movement with a large touch target. No requests are sent by this activity.

## Two-phone caregiver test

Install the same APK on both phones. Use a trusted local Wi-Fi network allowing peer connections. On the caregiver phone open Care → Receive requests. Keep that screen visible. On the sender open Care → Connect to caregiver. Enter the private IPv4 address and the 20-character code, then open the board. Keep the code out of screenshots. Guest network isolation, VPNs and firewalls may block TCP 41713.

Confirm a phrase. The sender waits until the receiver chooses **On my way**. The reply is displayed and can be spoken on Speak with an English offline voice enabled. Only one request can be pending. Later phrases stay local until a reply. After 30 seconds without a reply, check directly. A disconnected session must be paired again. Leaving the receiver screen ends the session. This is not an emergency channel.

<p><img src="docs/care.png" width="32%" alt="Caregiver pairing"> <img src="docs/story.png" width="32%" alt="Single movement story activity"></p>

## Screen-off sessions

On Speak, start listening, then scroll to Listening tools → Listen with screen off. Allow notifications, resume if prompted, and press the control again. Confirm and verify the ongoing notification before locking. Use its Stop action to end capture. The opt-in microphone service uses a partial wake lock for up to 30 minutes. Leaving Speak ends background mode. Process termination, manufacturer power management and sensor availability can interrupt listening. There is no automatic restart.

## How recognition works

- Capture reads mono PCM at 16 kHz in 10 ms frames. A rolling noise estimate gates short impacts. Each detected onset yields a 120 ms feature window. The microphone and accelerometer share an elapsed-realtime clock for approximate alignment.
- Detector measures zero crossings, waveform differences, energy decay, peak magnitude, peak timing and early energy. A two-neighbour distance score with a per-calibration threshold and nearest-distraction margin rejects ambiguous events. Leave-one-out checks reject inconsistent training sets. No downloaded model or cloud service is required.
- The motion threshold uses the weakest quick or second-weakest full tap and strongest background peak, bounded below by a noise margin and a 0.004 m/s² floor. It measures changes between successive acceleration vectors. If all three quick or at least four of five full movements reach the threshold, automatic mode checks peak acceleration change near the acoustic onset. Loss of paired motion pauses recognition. A knock from another person on the same surface can still pass.
- Choice uses the phrase highlighted at estimated onset, requires confirmation, rejects stale events and lets previews expire. Listening is gated during speech and briefly after touchscreen contact.
- Test lab scores the same paired trial twice. The microphone-only reference uses the same features with the motion condition removed. The exported CSV preserves both decisions. See [field protocol](docs/Field-test.txt).

## Build and test

Android 8.0 or later, min SDK 26, compile and target SDK 35. Native Java and Android framework widgets. No embedded browser. The team chose Java for a small build without third-party runtime dependencies.

Open this folder in Android Studio with JDK 17, SDK Platform 35 and Build Tools 35.0.0. Use the bundled Gradle 8.10.2 wrapper and Android Gradle Plugin 8.8.2. The first Gradle sync requires internet access.

    gradlew.bat :app:assembleDebug :app:testDebugUnitTest

On macOS or Linux use sh gradlew :app:assembleDebug :app:testDebugUnitTest. The debug APK is under app/build/outputs/apk/debug. Alternatively, on Windows with JAVA_HOME and ANDROID_HOME set, use the direct SDK build in Build-Prototype.ps1. Each developer machine signs its own test APK. Different keys require uninstalling the previous build first, which erases saved data. Export trials before doing so.

The supplied prototype APK was built directly with JDK 17 and Android SDK tools, then zip-aligned and signed with a local development key. The signing key is excluded from this project. The Gradle build itself has not been run here. The tests were run with JUnit 4.13.2 and Robolectric 4.14.1 using Android 14 and 15 runtimes. Screenshots are Android test renders.

## Validation status

Thirteen core tests include a real localhost socket exchange, an explicit reply and wrong-key rejection. Seven Robolectric tests run on Android 14 and 15 runtimes with injected data. These checks do not establish physical sensor accuracy, actual speech quality, lock-screen operation or two-phone Wi-Fi reliability.

## Privacy and appropriate use

RECORD_AUDIO supports local recognition. Audio is never saved. Calibration features, timing templates, phrases and trial rows stay in app storage unless a user exports trials or shares confirmed phrases with a paired receiver. INTERNET enables direct local sockets. There is no cloud backend. The session uses an ephemeral random pairing secret, fresh challenges and directional AES-GCM keys. The protocol has not had an independent security audit. A short event history is held in memory. Foreground service, microphone service, notification and wake lock permissions support optional screen-off sessions.

This is experimental partner-assisted communication. It requires a repeatable tap and the ability to follow a visual highlight. Keep another communication method available. It is unsuitable for emergencies or consent decisions.

## Related work and dependencies

[Android Switch Access](https://support.google.com/accessibility/android/answer/6301490?hl=en) provides scanning. [Scratch Input](https://www.chrisharrison.net/projects/scratchinput/Harrison_122.pdf) explores input on surfaces. [Knocker](https://dsp.inha.ac.kr/pdfs/IMWUT19_Knocker.pdf) explores joint acoustic and motion sensing. TapVoice applies personalised discrimination, an optional motion check and confirmation to everyday communication.

Build tooling includes the [Gradle wrapper](https://github.com/gradle/gradle/tree/v8.10.2) under its [included licence](gradle/LICENSE.txt). Tests use [JUnit](https://github.com/junit-team/junit4) and [Robolectric](https://github.com/robolectric/robolectric). These test libraries are not bundled into the APK.


