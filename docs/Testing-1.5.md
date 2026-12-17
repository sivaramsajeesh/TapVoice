# TapVoice 1.5 · Field guide

[Install the Android test build](https://github.com/sivaramsajeesh/TapVoice/releases/download/v1.5.0-rc.1/TapVoice.apk) • [Download the Windows x64 viewer](https://github.com/sivaramsajeesh/TapVoice/releases/download/v1.5.0-rc.1/TapVoice-Companion.zip)

Install over the public 1.4 APK on both phones. The signing certificate matches. Export trial data before updating. Android may require uninstalling 1.5 to go back to 1.4, which removes app data. Keep a separate communication method available. TapVoice is experimental and unsuitable for emergencies or consent decisions.

## What changed

| Capability | 1.4 | 1.5 test build |
|---|---|---|
| Recognition | Seven acoustic features and optional motion | Adds a low-frequency energy ratio, faster adjustment after 1.5 seconds of sustained noise and a dedicated accelerometer thread. Retrain to use the eighth feature. |
| Choice | Repeat to confirm | Optional three-second Quick Send for pinned movements and learned rhythms. Scanning still requires confirmation. One two-tap pattern per surface, movement, language and board. |
| Care | Local Wi-Fi and fixed port | Temporary port in QR and manual details, paired Bluetooth, optional background receiver and private alerts |
| Screen off | Activity held listening state | Service takes over capture, matching, speech and Care when the app leaves the screen. Unconfirmed choices clear at handoff. |
| Control | Built-in story | Adds a foreground timer and a paired desktop slide viewer |
| Data | Trial CSV | Also supports validated JSON board and preference transfer |

## Two phones

1. On A, install a local voice and test speech. Choose **Settings → Board → Care needs** and **Mode → Pinned phrase**. Pin a routine request. Keep Quick Send off. On Speak, put A flat on a firm surface, choose a comfortable movement and train with three examples and one off-table distraction. Use full setup if examples overlap.
2. On B choose **Care → Receive requests**. On A choose **Care → Scan caregiver QR** or enter the full address including the port and the temporary key. Pair within three minutes. Do not share the QR or key. Place A back in its original position and resume listening.
3. Move once, wait for the preview to finish and repeat. A should show delivery before B chooses a reply. Test all four replies. Send again and withdraw before B replies. Check that the request disappears on both. Break the link before a reply. A must never claim acknowledgement or resend automatically. Check directly if uncertain.
4. Disconnect. Pair the devices in Android Bluetooth settings. Turn Wi-Fi off. On both phones open **Care → Bluetooth · paired devices**. Grant Nearby devices access if requested and reopen the option. On B select receive. On A select B by name and enter B’s temporary key. Repeat step 3. Try a wrong key separately and expect disconnection.
5. After pairing, enable **Receive in background** on B and check the ongoing notification. Lock B. Send from A. Expect a generic alert without the phrase on the lock screen. Unlock and open Care to reply. Check Android notification channels, volume and Do Not Disturb if silent. Test withdrawal while locked.
6. On A choose a nonvisual mode, enable speech, then **Speak → Listening tools → Listen with screen off**. Grant notifications and start again if prompted. Wait for the notification before locking. Make a routine request, check the spoken reply and press Stop. Confirm the microphone indicator clears. Repeat through the 30-minute expiry on both devices. Manufacturer battery management, missing sensors, unavailable voices or process death may stop sessions early.
7. Turn on Quick Send in Settings. A pinned movement should give a cue. Move again or touch the screen inside three seconds to cancel. Then allow one to complete. Repeat with a learned rhythm. Verify that two-tap patterns cannot be assigned to two tiles in the same profile. Check Eyes-free scan and Visual scan still wait for confirmation. Compare vibration on and off for self-triggering.
8. Edit a harmless phrase, choose a pin and teach a rhythm. Save a backup. Restore on the second phone, inspect the counts and cancel first. Confirm replacement only on a test device. Check language, pin and rhythm, preserved local calibration and trials, and Quick Send off. Invalid files must leave settings intact. JSON is plaintext and may include sensitive phrases. Keep it private. It excludes audio, calibration, pairing secrets, trial data and history.

## Control

Disconnect Care and end screen-off use. Start listening and open **Speak → Listening tools → Control**. Keep the screen open. Leaving Control resets the timer and disconnects the viewer.

- Choose 10 seconds. Two taps start, pause or resume. Wait over 1.2 seconds between groups. Confirm restart with two groups of three. Use four evenly spaced taps about 450 ms apart for an extra minute, or teach a 4–6 tap pattern. Test spoken remaining time with an offline English voice and the completion tone with media volume up. Stop and reset by touch.
- Extract the Windows ZIP and open **TapVoice.cmd**. Choose a trusted PDF or folder of numbered PNG or JPEG slides. Click **Pair phone**. Use a trusted private LAN and allow the viewer only on that network. Select **Connect slide viewer** on the phone. Scan, return the phone to the calibrated position and confirm. Two taps advance, three go back. Compare slide numbers at the first and last pages. Try full screen, Escape and Disconnect. Only next and previous commands and page counts travel over this separate encrypted session. Check that no phrase or care request fires.

## Evidence and decision criteria

The two-minute desktop loopback run completed 96 replies and 23 withdrawals in one session. The slowest complete exchange took 7 ms. This measures local protocol overhead only. Desktop tests also rendered generated two-page PDF and image decks, checked both boundaries and verified an invalid command disconnected. Android 14 and 15 Robolectric checks use synthetic events. Physical accuracy, battery drain, Bluetooth range and real notification delivery remain unverified.

Run four guided ten-trial sets per device, surface and movement. Keep the phone still. Include speech, claps, nearby knocks and media playback. Separately test a noisy fan, other people tapping the same surface and vibration feedback. Record misses and unintended actions even outside trial windows. Aim for at least 18 of 20 intended actions, at most one false acceptance in 20 distractions, median onset-to-decision under 300 ms, zero false acknowledgements and zero unintended actions. Repeat in additional environments before making reliability claims.

Share the trial CSV, phone models, Android versions, placement, room noise, chosen movement, mode, and redacted screenshots of the sensor panel, run summary, delivery, reply, withdrawal, disconnect and slide position. Include actual versus expected counts and any missed alerts. Omit backups, pairing codes, personal messages and identifiers.

## Round 2 demonstration

1. Show why precise touch is difficult when a phone is out of comfortable reach. Demonstrate the same routine phrase with a large touch tile and a comfortable movement on a tray.
2. In Test lab, compare one real movement with an off-table sound. Show the measured motion and distance. Report the actual result even if both models agree.
3. Send an eyes-free request. Pause at Delivered before a partner replies. Demonstrate cancellation. Explain how human acknowledgement differs from delivery.
4. Disconnect Care. Use the same surface to advance a laptop slide. Finish with measured trial counts, failures and limitations.

## Build the Windows viewer

Use a Windows x64 JDK 17, [Apache PDFBox app 3.0.8](https://repo.maven.apache.org/maven2/org/apache/pdfbox/pdfbox-app/3.0.8/) and [ZXing Core 3.5.3](https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/). The PowerShell script checks both JAR hashes. Use a fresh output directory.

    ./companion/Build.ps1 -Jdk $env:JAVA_HOME -PdfBox ./pdfbox-app-3.0.8.jar -Zxing ./core-3.5.3.jar -Out ./build/viewer
    ./build/viewer/runtime/bin/java.exe -Djava.awt.headless=true -cp "build/viewer/classes;build/viewer/lib/*" in.tapvoice.app.ViewerTest

The viewer includes an Amazon Corretto runtime and its legal files. The launcher runs locally. The desktop test uses loopback sockets.
