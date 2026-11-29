# QuietType Permissions

This document tracks every Android permission QuietType requests and why. Keep it current with each release.

## Implemented capabilities

| Permission / capability | Required for | Current status |
| --- | --- | --- |
| `INTERNET` | Explicit user-initiated ASR model downloads | Declared for the Models screen download action. Downloads must use HTTPS and SHA-256 verification before a model archive is marked downloaded; network is not used for dictation, telemetry, or cloud transcription. |
| `ACCESS_NETWORK_STATE` | Warning before a model download on a metered network | Normal install-time permission, no runtime prompt. Used only to check `ConnectivityManager.isActiveNetworkMetered` when building the download confirmation dialog, so the user is warned that a large download may cost mobile data. No connection details are read, logged, or transmitted. |
| `RECORD_AUDIO` | Capturing speech while the user explicitly starts dictation | Runtime permission requested from onboarding or Settings. Granting permission does not start capture. The overlay starts the foreground local dictation service only while dictation is active: hold-to-talk captures while pressed, and tap-to-toggle captures until the next non-drag tap. Audio is fed to the on-device sherpa-onnx recognizer and is not persisted. |
| `FOREGROUND_SERVICE` | Running a visible service while microphone capture is active | Declared for the recording shell. The service shows a persistent low-importance notification while active. |
| `FOREGROUND_SERVICE_MICROPHONE` | Android foreground-service type for microphone capture | Declared for `QuietTypeRecordingService` so microphone capture happens under the explicit microphone foreground-service type. |
| `POST_NOTIFICATIONS` | Showing foreground-service status on Android versions that gate notifications | Declared so the app can present the microphone foreground-service notification. Requested at runtime on Android 13+: once when onboarding finishes, and on first launch after an update for installs that already finished onboarding. Denying is fine — dictation still works; the notifications are status indicators (the mic-live notification and the ready indicator). The dictation notification carries a Stop action. |
| `VIBRATE` | Haptic ticks on record start/stop and on failures | Normal permission (never prompted). Brief 30 ms ticks on record start/stop and a double pulse on failure so state changes are perceptible without looking at the overlay. Vibrator failures are swallowed and never affect the dictation flow. |
| Input method service binding (`android.permission.BIND_INPUT_METHOD`) | User-enabled alternative dictation surface: the QuietType voice keyboard | Registered in the app manifest (`QuietTypeImeService`). The keyboard shows a mic button and a status line, runs the same local recording service, and inserts transcripts through the standard `InputConnection` (`setComposingText`/`commitText`) — the most reliable insertion API, and the fallback for apps where accessibility insertion fails. It reads nothing from the target app beyond what the input framework hands every keyboard; the transcript stays in-process. Sessions started from the keyboard are marked with an origin so the accessibility overlay never double-inserts them. |
| Package visibility (`<queries>` launcher-intent declaration) | Listing installed apps in the per-app language profile picker (Settings) | A narrow manifest declaration — not `QUERY_ALL_PACKAGES` — that makes other apps' launcher intents visible so the picker can show apps by their display names. The list is built on-device when the picker opens and is never stored, logged, or sent anywhere. Choosing an app stores only its package name and the assigned profile id in local preferences. |
| Accessibility service binding (`android.permission.BIND_ACCESSIBILITY_SERVICE`) | User-enabled service that detects focused editable fields and hosts the keyboard-adjacent mic preview control | Registered in the app manifest. The service requests window-content capability so Android can identify focused editable fields. It now listens to focus, click, text, and window-content events, falls back to Android's active focused input node when an event source is missing, posts a low-importance “QuietType floating button ready” notification while connected, hides for password fields by default, and shows a draggable accessibility overlay with separate drag, mic, and hide-here controls. Settings includes an editable test field so users can trigger the actual overlay after enabling the service. On explicit dictation, it reads the focused field text at insertion time and calls `ACTION_SET_TEXT` with locally recognized transcript text. |

## Planned permissions

| Permission / capability | Required for | Notes |
| --- | --- | --- |
| Optional release/update metadata | Future update checks or model catalog refreshes | Not implemented. Any future network metadata must remain explicit and documented; avoid in offline/F-Droid flavor if practical and never use for cloud transcription by default. |
| Input method service | Optional QuietType keyboard fallback | More reliable text insertion, but user must switch keyboards. |

## Permissions intentionally avoided

- Contacts, calendar, location, SMS, call log, camera, and account permissions are not part of the product scope.
- Overlay permission (`SYSTEM_ALERT_WINDOW`) should not be needed for the MVP if the accessibility overlay is sufficient.
- Network permission is limited to real, user-initiated model download code.

## Sensitive-field policy

QuietType should not dictate into password fields or other fields Android marks as sensitive. The app hides or disables the dictation button when such a field is detected by default.
