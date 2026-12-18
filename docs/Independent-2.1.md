# TapVoice 2.1 RC4 • Two-phone field test

Use test names and everyday requests. Keep an independent way to communicate available. This is an experimental communication aid. Never rely on it for emergencies, medical decisions or guaranteed delivery.

## Before disconnecting the internet

1. Install [the same APK](https://github.com/sivaramsajeesh/TapVoice/releases/download/v2.1.0-rc.4/TapVoice.apk) on both ARM64 Android phones. Install over the old version to preserve app data. On the patient phone, verify a known phrase, profile and old rhythm first. The new Care protocol requires both phones to update.
2. Install an offline Android voice for the chosen language and English for spelling. Check media volume. Under **Settings → Offline conversation → Model options**, verify Qwen3-0.6B is ready if you want AI. Existing model files are reused. Test without the model on a second installation before downloading it there.
3. Choose **Settings → Mode → Start a conversation**. Start with English, 2.6 seconds per choice and 8 seconds to confirm. Enable the four-tap mic switch. Add a familiar name in **My words**. Keep Quick Send off for this test. Independent drafts always require confirmation.
4. Calibrate on a rigid surface. Leave the phone in place. The mic switch needs a profile with distinct vibrations. If you see Mic only, record that and check placement. In **Speak → Listening tools → Teach a rhythm**, choose **Word · Water**, then **2 taps**. Give three examples, waiting for Ready each time. If two taps already mean I need a break, use **Listening tools → I need a break · Change shortcut → Word · Water** instead of training again. Choose 4 seconds per phrase for a slower scan. Train **Topic · Comfort** with three taps. Four rapid taps are reserved when the switch is enabled.
5. Pair the phones in Android Bluetooth settings. Disable Wi-Fi and mobile data, leave Bluetooth on. On the caregiver phone choose **Care → Bluetooth · paired devices → Receive on this phone**. On the patient phone choose **Care → Bluetooth · paired devices**, select the caregiver device and enter the five digits shown by the receiver. Confirm both sides are connected. Keep the receiver visible for the demo. Return to Speak with the patient mic off.

## Demo without touching the patient phone

1. Tap four times about one third of a second apart. Wait for listening to become ready. The phone should stay quiet until you move.
2. Tap twice as trained, then pause. Expect Water. For the no-shortcut path, move once, then select Food and drinks and Water. Always make **one movement after the option finishes and the short tone sounds**. Wait for the next item to skip.
3. Hear the first suggestion, then choose **Add a detail → Cold**. During preparation a movement after the prompt skips AI. Check the source label. **Qwen** means a validated model result was used. **Built-in** means local templates. Exact wording may vary.
4. Choose a suitable sentence. Wait through its entire preview. Check the caregiver phone is still empty. Move once after the confirmation tone. Expect speech, delivery status and a separate caregiver reply. Record elapsed time from the first Water tap to confirmation.
5. On the caregiver phone choose **Write or dictate reply**, enter “I will bring it after lunch” or use Dictate offline where Android supports it, review and send. Expect attribution on the patient phone. Select **Thank you**, confirm it and acknowledge it on the caregiver phone. Select **Finish** to return to silent standby. Tap four times to stop the microphone.
6. Repeat with **Ask something**, then **Spell something**. Choose the U through Z group, W, the A through E group and A. Choose Water from local completions, then Use spelling. With Qwen installed, try Suggest words after two letters and wait for the choices or skip after the tone. Check Delete and Space. English spelling is limited to 24 characters per entry.

## Caregiver-initiated exchange

1. On the speaker phone check **Read caregiver questions aloud** under Offline conversation. Enable speech, test the offline voice and leave Speak listening. Wait until no request is outstanding.
2. On the receiver choose **Ask a question** and send “Would you like tea or coffee?” Listen for the entire question on the speaker phone before any answer. To try the built-in choices, move after the preparation tone to skip Qwen if installed.
3. Wait for “coffee, please” and its tone. Move once. Let the confirmation time out and check that the receiver got nothing. Try again and confirm after the preview tone. Check that exactly one answer arrives.
4. Repeat using **Hear the question again**. Then start a screen-off session, lock the phone and send another question. Try replacing a question while a preview is open. The earlier preview must not send.
5. With the microphone stopped, send another question. It should wait until listening resumes. Test the privacy switch separately with automatic reading disabled.

## Spoken scan and stop gesture

With a motion-capable surface and the four-tap switch enabled, switch to Visual scan. Check Speech and Read highlighted phrases. Listen to a full pass and compare the audio to each highlight. After the tone for No, try three rapid taps and verify no preview. On the next pass try one tap. After the preview tone, tap four times about 300 ms apart. Confirm the microphone turns off and the receiver gets nothing. Repeat the stop gesture during an incoming question’s reply options, then verify that isolated taps still preview and confirm normally. Start after the tone because speech suppresses detection.

## Deliberate failure checks

| Check | Expected result |
|---|---|
| Leave the preview untouched for 5, 8, 12 and 20 seconds with each matching setting | Selection cancels. No request appears. |
| Wait through two complete menu cycles | Silent standby. Move within 60 seconds to resume. After 60 seconds expect a fresh menu. |
| Choose Water, Warm, Later, Undo last word, Start again | Draft changes, then clears. Nothing is sent. |
| Disconnect before confirming, then reconnect | Local-only announcement. No replay. |
| Choose Withdraw message before a reply | Receiver clears the request. The sender announces withdrawal and returns to quiet standby without scanning topics or Thank you. A previously opened reply cannot answer a later request. |
| Skip generation, test no model, then try a slow model | Built-in options remain usable. No late replacement of a running scan. The eight-second budget starts after the preparation prompt. |
| Try speech, a clap, music, a chair bump, a nearby tap and the phone’s own speech | Record any activation, wrong selection or send separately. Stop testing immediately if an unintended send occurs. |
| Choose Hindi, Malayalam and Tamil with matching offline voices | Verify spoken topics, detail labels, literal words and confirmation. Report any mispronunciation or missing voice. |
| Export settings and restore on a spare test installation | Check custom words, board and shortcut assignments. Backups contain personal words. Do not post them publicly. |

## Locked session

While listening and idle, explicitly start **Listen with screen off · 30 min** and allow notifications. Lock during a detail menu. Move once after a tone, then unlock and verify the same thought. Lock during a preview and check it is cancelled. From locked standby start a new thought. Verify Stop in the notification separately, then run a full session and check the spoken warning near 29 minutes 30 seconds and shutdown at 30 minutes. A stopped mic cannot be started from a locked phone. Background sessions disable the visible four-tap switch. Use Stop listening in the menu or the notification.

## What to record

Send phone models, Android versions, language, surface, distance, Mic only or Mic + motion, speed, confirmation window, Qwen readiness and connection type. Capture the source label, pending preview, delivered state and attributed reply with fictional messages. Export Test lab CSV for sensor trials. Log conversation attempts separately because the CSV measures detector events.

| Attempt | Intended action | Observed choice | AI or built-in | Time to confirm | Delivered | Correct reply | Cancelled or wrong send |
|---|---|---|---|---|---|---|---|
| 1 | Water, Cold | | | | | | |

Targets for real hardware are 9/10 starts, at least 90% shortcut recognition, 8/10 useful AI situations, routine shortcuts within 15 seconds, all controlled cancellations and fallback cases successful, 30 minutes locked, zero wrong acknowledgements or unintended transmissions and no patient touchscreen use after setup. These are unmeasured targets.
