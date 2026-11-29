# QuietType Privacy Policy

QuietType is designed to be privacy-first. This document describes the intended privacy behavior for the app as it is developed. It must be updated before every public release.

## Summary

- Voice dictation is processed on-device by default.
- Audio is not sent to cloud transcription services.
- Transcripts are not sent to the developer.
- Dictation history is off by default; if enabled, saved entries stay in private app storage and can be deleted.
- No analytics or telemetry are enabled by default.
- Any network use must be visible, user-initiated, and documented here.

## Audio

QuietType uses the microphone only while the user actively starts dictation. Hold-to-talk starts capture on press and stops on release; tap-to-toggle starts or stops capture on each non-drag tap. Granting microphone permission by itself does not start capture. Active dictation opens `AudioRecord` locally, feeds audio into the on-device sherpa-onnx recognizer, and shows a visible notification. The app does not persist raw audio unless a future feature explicitly asks for user consent and this policy is updated.

## Transcripts

Dictated text is inserted into the user's chosen input field. The Accessibility service receives final transcripts over an in-process event bus from the local dictation service (no broadcasts) and reads the focused node's existing text at insertion time so it can append the recognized text instead of overwriting the field. After inserting, the service reads the focused field back once to verify the text landed. If insertion fails or cannot be verified (for example the focused field was lost or the app refuses accessibility text insertion), the transcript is placed on the system clipboard as a fallback and a toast says so; sensitive fields are never inserted into and never copied to the clipboard. Quick correction also runs from an explicit overlay tap and reads/rewrites only the currently focused editable field; it uses built-in local cleanup or a downloaded local correction model and does not send field text to a network service. Transcript history is off by default. If the user enables local history, QuietType saves only successful final dictation text entries in private app storage, never raw audio or live partial text. The History screen lets the user copy individual entries, delete individual entries, or clear all saved entries.

## Accessibility service

QuietType includes an AccessibilityService registration so users can enable the keyboard-adjacent dictation mode from Android settings. This capability is needed to detect focused editable fields and place a mic control next to the normal keyboard. The service looks at accessibility metadata needed to decide whether a focused node is editable or password/sensitive. It reads the focused field text only when inserting an explicit final dictation result. It hides or disables the overlay for sensitive fields by default.

## Voice keyboard (input method)

QuietType also offers an optional voice keyboard (`InputMethodService`) enabled separately in Android settings. It shows a mic button and a status line, runs the same on-device recognition (no new data flows — the transcript never leaves the device or the app process), and inserts text through the standard input-framework connection. Live text appears as composing ghost text; the final transcript is committed directly. Dictations are tagged with the surface that started them, so a keyboard session is never also inserted through the accessibility service and vice versa. When accessibility insertion fails in an app, QuietType may offer opening the system keyboard picker to switch to the voice keyboard for that app; the offer is shown at most once per app.

## Local preferences

QuietType stores a small set of local preferences, such as onboarding completion and settings for dictation interaction, local-dictation-only mode, sensitive-field behavior, selected model ID, and model install markers. These preferences stay in the app's private storage and Android backup is disabled for the app.

Per-app language profile defaults store an app package name together with the assigned profile id. To make the assignment picker usable, QuietType declares narrow package visibility (launcher-intent `<queries>` — not `QUERY_ALL_PACKAGES`), so the picker can show installed apps by name; the app list itself is built on-device when the picker opens and is never stored or transmitted.

## Model files

ASR models may be downloaded after the user chooses a model. The UI starts explicit HTTPS model downloads, verifies the artifact SHA-256 before storing a downloaded/prepared marker, writes verified artifacts under the app's private `filesDir/models/` directory, unpacks runtime files into a private `runtime/` directory, and deletes those private files when the user deletes a model. Once the runtime files are verified, the downloaded archive is deleted so the model occupies only its extracted size; correction models keep their artifact file because the engine reads it directly. The default sherpa-onnx Parakeet TDT v3 int8 archive is locked to a real GitHub release URL and SHA-256 checksum; it supports Danish and other European languages but is a large download. Model licenses and approximate sizes must be shown before download.

## Network

QuietType declares network access for explicit user-initiated model downloads; `ACCESS_NETWORK_STATE` is declared only so the download confirmation can warn when the active network is metered (mobile data). Network access is not used for cloud transcription, telemetry, or dictation. The offline/F-Droid flavor should avoid network access during dictation and may need a bundled-model or side-loaded-model path.

## Diagnostics

Crash reports, logs, analytics, or diagnostics must be off by default unless implemented in a privacy-preserving and explicitly disclosed way. Logs must avoid audio, transcript text, and focused-field content.

## Data deletion

Settings and History provide controls to delete downloaded models, local preferences, individual history entries, and all saved history entries.

## Third parties

Third-party dependencies and model providers must be documented in release notes and license/NOTICE files. Proprietary analytics or advertising SDKs are not part of the planned app.
