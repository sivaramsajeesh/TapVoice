# TapVoice 2.0 RC1 · Conversation field test

[Download the APK](https://github.com/sivaramsajeesh/TapVoice/releases/download/v2.0.0-rc.1/TapVoice.apk) for Android 8+ on 64-bit ARM. Install this development-signed build on both phones. It uses the previous prototype signing key. Back up settings first if you need to preserve a profile. The Care protocol changed, so start a new session. The Windows slide protocol is unchanged.

## First run on one phone

1. Before installing the model, open **Speak → Conversation → Try a practice question**. Enter “Would you like tea or coffee?” and check that the offline choices include tea and coffee. Select one. Wait 16 seconds without confirming. Nothing should be sent. Touch works without microphone permission.
2. Open **Settings → Offline conversation → Model options → Download** on Wi-Fi. Allow at least 500 MB free and keep Settings visible until the model is installed. The download is optional. To avoid network access on the phone, transfer the [exact Qwen3-0.6B Q4_K_M file](https://huggingface.co/unsloth/Qwen3-0.6B-GGUF/resolve/50968a4468ef4233ed78cd7c3de230dd1d61a56b/Qwen3-0.6B-Q4_K_M.gguf?download=true) and choose **Import Q4_K_M file**. A different quantization will fail verification.
3. Enable airplane mode and repeat practice with “What would you like to do this evening?” Look for **AI drafts**. An offline fallback label means the model did not produce a usable answer. Note the first and second response times. Choose **Use offline choices now** to skip waiting.
4. Choose **Build a sentence**. Tap cold, water and please. Select **Draft sentence** and check whether the draft retains all three ideas. Select it and confirm separately. You can always choose **Use my exact words** instead.
5. Choose **Translate a phrase**, type “I need water” and select Malayalam. Expect “എനിക്ക് വെള്ളം വേണം” beside the original. The built-in set has 26 entries across English, Hindi, Malayalam and Tamil. Other translations are experimental. In desktop trials the small model gave incorrect translations, especially in Hindi and Malayalam. Check with a fluent speaker. Install local Android voices for spoken output.
6. Enable **Rank phrases by use & time** in Settings. Confirm a board phrase several times. Check **My usual phrases** and, with the model installed, **Suggest what to say next**. Ranking uses local counts per board position and six-hour period. The last board phrase stays in memory for suggestions. Reset counts when changing boards or users if needed.

## Two phones

1. Put both phones on trusted local Wi-Fi. On the caregiver phone open **Care → Receive requests**. Use **Care → Scan caregiver QR** on the communicator phone. For Bluetooth, pair in Android first and use the paired-device option on both phones. Keep the caregiver on Care and the communicator on Speak.
2. On the caregiver phone choose **Ask a question**. Type or use **Dictate offline** on a compatible Android 12+ device with an installed recognition language. Review before sending. Try “Would you like tea or coffee?” The model is needed only on the device generating drafts or custom translations.
3. Open **Reply to caregiver** on the communicator phone. Select a draft, then **Confirm & share**. Only the confirmed phrase should appear on the receiver. Try **Translate for me** and acknowledge the request. Verify delivery and acknowledgement separately. A queued question does not guarantee receipt.
4. With a trained surface, speech enabled and listening active in the foreground, choose **Read aloud & scan**. Move once about half a second after an option finishes. After the preview finishes, wait another half second and move again to confirm. Waiting cancels the preview. Quick Send never confirms a Conversation draft. Audible previews can be heard by others. Automatic question opening is opt-in and requires an idle Speak screen. End background listening before using Conversation.
5. While previewing, send a replacement question or disconnect. The old selection should close. Repeat in Bluetooth mode. Check normal board speech, rhythm training, microphone standby and the Windows viewer separately.

## Test boundaries and privacy

The prototype is for everyday communication. Do not rely on it for emergencies, medical instructions or consent. Sensitive-word rules are incomplete. Reject incorrect drafts. No API key is used. The optional download contacts Hugging Face. Inference runs locally in a separate Android process using [llama-android](https://github.com/ffmpegkit-maintained/llama-android) and [Qwen3](https://huggingface.co/unsloth/Qwen3-0.6B-GGUF). Questions and confirmed phrases travel between paired phones over the encrypted Care connection. Use a trusted keyboard. Model options also allow removal.

The automated suite covered 25 core checks and 32 simulated Android 14/15 UI checks. Desktop model tests were separate. Physical ARM inference, phone thermals, offline dictation, movement accuracy and two-phone radio behaviour still require device tests.

Share phone models, Android versions, time to first draft, the exact non-private test question, screenshots of the model status and resulting choices, and any wrong or unexpected sends. Avoid sharing pairing secrets or personal conversations.

APK SHA-256 `b41272dba0ce975930d3213822b7914c64e9b8c8d0dbd7d550245c5e1f071e20`

Model SHA-256 `ac2d97712095a558e31573f62f466a3f9d93990898b0ec79d7c974c1780d524a`
