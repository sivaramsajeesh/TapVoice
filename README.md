# TapVoice

**One repeatable movement, six phrases.** A native Android communication board for someone who can tap a nearby surface and follow a visual highlight but struggles with precise touchscreen control or speech.

[Download the Android APK](https://github.com/sivaramsajeesh/TapVoice/releases/latest/download/TapVoice.apk) · [Releases](https://github.com/sivaramsajeesh/TapVoice/releases) · [Field testing](docs/Field-test.txt)

Android 8.0 and newer. This is a development-signed prototype. The microphone is optional for touch use.

<p><img src="docs/board.png" width="30%" alt="TapVoice phrase board"> <img src="docs/lab.png" width="30%" alt="Sensor comparison lab"> <img src="docs/settings.png" width="30%" alt="Language and scanning preferences"></p>

## Version 1.2

Choose Desk, Tray, Counter or Other at the top of Speak. Each slot remembers one calibration locally. Resume only with the same placement. Retrain after moving the phone or changing cases. Settings → Large phrases enlarges the tiles and hides the decorative wave on Speak.

Test lab shows live microphone and accelerometer levels. The motion meter fills at the learned threshold. The live peak covers 350 ms, while classification uses a shorter window around sound onset. Select a noise type before Test noise. Paired results count distractions blocked and intended taps lost to the motion check.

## First conversation

1. Rest a phone flat on a firm surface within sight. Check **Settings → Language** and **Test local voice**. English, Hindi and Malayalam have editable boards. Install the relevant offline Android voice if necessary. Navigation and calibration instructions are in English.
2. On **Speak**, press **Start setup** and allow the microphone. Wait quietly during the room check. Tap the surface once per prompt for five examples. Have a partner make three short distracting sounds away from the table, one per prompt.
3. Check the badge. **Mic + motion** requires a matching vibration. **Mic only** means motion is disabled or unreliable. Moving the phone requires a new calibration.
4. When a phrase lights up, tap once. Once the preview appears and the brief guard interval ends, tap again within eight seconds. Do nothing to cancel. With no installed local voice the app displays the text. A partner can also touch the same tile twice, pausing half a second between touches.
5. **Settings** offers four scanning speeds and a two/three-tap mode for quick access to the first two phrases. Other phrases remain accessible by touch. Leaving the app or opening Settings pauses capture. Resume on the same surface or retrain.

## How recognition works

- Capture reads mono PCM at 16 kHz in 10 ms frames. A rolling noise estimate gates short impacts. Each detected onset yields a 120 ms feature window. The microphone and accelerometer share an elapsed-realtime clock for approximate alignment.
- Detector measures zero crossings, waveform differences, energy decay, peak magnitude, peak timing and early energy. A two-neighbour distance score with a per-calibration threshold and nearest-distraction margin rejects ambiguous events. Leave-one-out checks reject inconsistent training sets. No downloaded model or cloud service is required.
- The motion threshold uses the second-weakest tap and strongest background peak, bounded below by a noise margin and a 0.004 m/s² floor. It measures changes between successive acceleration vectors. If at least four of five taps reach the threshold, automatic mode checks peak acceleration change near the acoustic onset. Loss of paired motion pauses recognition. A knock from another person on the same surface can still pass.
- Choice uses the phrase highlighted at estimated onset, requires confirmation, rejects stale events and lets previews expire. Listening is gated during speech and briefly after touchscreen contact.
- Test lab scores the same paired trial twice. The microphone-only reference uses the same features with the motion condition removed. The exported CSV preserves both decisions. See [field protocol](docs/Field-test.txt).

## Build and test

Android 8.0 or later, min SDK 26, compile and target SDK 35. Native Java and Android framework widgets. No embedded browser. The team chose Java for a small build without third-party runtime dependencies.

Open this folder in Android Studio with JDK 17, SDK Platform 35 and Build Tools 35.0.0. Use the bundled Gradle 8.10.2 wrapper and Android Gradle Plugin 8.8.2. The first Gradle sync requires internet access.

    gradlew.bat :app:assembleDebug :app:testDebugUnitTest

On macOS or Linux use sh gradlew :app:assembleDebug :app:testDebugUnitTest. The debug APK is under app/build/outputs/apk/debug. Alternatively, on Windows with JAVA_HOME and ANDROID_HOME set, use the direct SDK build in Build-Prototype.ps1. Each developer machine signs its own test APK. Different keys require uninstalling the previous build first, which erases saved data. Export trials before doing so.

The supplied prototype APK was built directly with JDK 17 and Android SDK tools, then zip-aligned and signed with a local development key. The signing key is excluded from this project. The Gradle build itself has not been run here. The tests were run with JUnit 4.13.2 and Robolectric 4.14.1 using Android 14 and 15 runtimes. Screenshots are Android test renders.

## Validation status

Ten core tests exercise generated signals, motion fallback, distraction rejection, ambiguous calibration, silence, scan timing, grouped input and confirmation. Five Android tests run on each of two SDK versions and cover screens, permission prompts, calibration with injected examples, confirmation, comparison records and lifecycle cleanup. No physical-user accuracy, energy, timing or speech-quality result is claimed.

## Privacy and appropriate use

The sole requested permission is RECORD_AUDIO. There is no camera, network permission or background recording service. Numerical calibration features for up to four surfaces stay in private storage until replaced or forgotten. Raw audio is never saved. Personal phrases, preferences and labelled test outcomes stay in private app storage. Only the user-selected CSV destination receives exported data. Speech is delegated to an installed Android voice designated local. The screen stays awake during active listening. Stop the microphone when finished.

This is experimental partner-assisted communication. It requires a repeatable tap and the ability to follow a visual highlight. Keep another communication method available. It is unsuitable for emergencies or consent decisions.

## Related work and dependencies

[Android Switch Access](https://support.google.com/accessibility/android/answer/6301490?hl=en) provides scanning. [Scratch Input](https://www.chrisharrison.net/projects/scratchinput/Harrison_122.pdf) explores input on surfaces. [Knocker](https://dsp.inha.ac.kr/pdfs/IMWUT19_Knocker.pdf) explores joint acoustic and motion sensing. TapVoice applies personalised discrimination, an optional motion check and confirmation to everyday communication.

Build tooling includes the [Gradle wrapper](https://github.com/gradle/gradle/tree/v8.10.2) under its [included licence](gradle/LICENSE.txt). Tests use [JUnit](https://github.com/junit-team/junit4) and [Robolectric](https://github.com/robolectric/robolectric). These test libraries are not bundled into the APK.


