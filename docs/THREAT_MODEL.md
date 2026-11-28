# QuietType Threat Model

## Assets

- User speech audio.
- Dictated transcript text.
- Focused input-field content visible through accessibility APIs.
- Downloaded model files.
- User preferences, including accessibility/IME configuration.
- Release signing keys and build artifacts.

## Privacy and security goals

- Keep speech recognition local by default.
- Avoid collecting audio, transcripts, or analytics.
- Make powerful permissions understandable and narrowly used.
- Verify downloaded model files before use.
- Provide user controls to delete local data.
- Produce reproducible, auditable release artifacts where practical.

## In scope

- Accidental network transmission.
- Overbroad logging of transcripts or focused-field content.
- Malicious or corrupted model downloads.
- Accessibility-service misuse or excessive data access.
- Clipboard leakage if clipboard fallback is enabled.
- Build/release artifact tampering.

## Out of scope

- Compromised/rooted operating systems.
- Malicious keyboards or apps outside QuietType.
- Hardware microphone compromise.
- Users intentionally pasting dictated text into third-party cloud apps.

## Mitigations

- Offline-first architecture with no telemetry.
- Explicit user consent for model downloads.
- HTTPS plus checksum verification for model files; the sherpa-onnx runtime AAR is pinned to a SHA-256 verified release asset by the build.
- No raw-audio persistence by default.
- No transcript history by default; opt-in history stores final text only in private app storage and provides per-entry/all-entry deletion.
- Accessibility service activates only around editable fields and user-triggered dictation.
- Sensitive-field blocking.
- Clipboard fallback disabled by default and clearly labeled if added.
- Signed releases with published checksums.

## Accessibility data surface (actual behavior)

What the accessibility service reads, and when (verified against `QuietTypeAccessibilityService.kt`):

- **Event intake:** The service handles only focus/window-relevant event types (`TYPE_VIEW_FOCUSED`, `TYPE_VIEW_CLICKED`, `TYPE_VIEW_TEXT_CHANGED`, `TYPE_VIEW_TEXT_SELECTION_CHANGED`, `TYPE_WINDOW_CONTENT_CHANGED`, `TYPE_WINDOW_STATE_CHANGED`, `TYPE_WINDOWS_CHANGED`). All other events are ignored. There is no event throttling today; content-changed events are handled at the rate the system delivers them, but they are used only to re-evaluate field metadata.
- **Metadata only, on the event path:** For focus detection the service extracts only field metadata — package name, class name, focus/editable/password flags, view id, and hint text (`toFocusedFieldSnapshot`). Field **content** is not read on this path.
- **Field text, only on explicit actions:** The focused node's existing text and selection are read only when the user explicitly triggers dictation insertion or Fix. Fix reads, corrects, and rewrites only the currently focused editable field.
- **Sensitive fields:** Password fields and fields whose metadata matches the sensitive-term list are blocked from insertion and correction by default, and the overlay is hidden for them.

## Removed: transcript broadcast spoofing (Android 8–12)

Earlier versions delivered transcripts and session events via context-registered broadcasts. On Android 8–12, `RECEIVER_NOT_EXPORTED` is ignored, so any app could have spoofed or eavesdropped on those implicit broadcasts (verified during the 2026-11 review). Since P0.2 (`890086b`) transcripts and session state travel over the in-process `DictationSessionBus` only; no broadcasts remain, and no transcripts cross process boundaries.

## Fix → local-LLM data flow

When the user taps Fix, the focused field's existing text (and hint) is passed to the correction pipeline. With the SmolLM2 correction model enabled and downloaded, the text is processed by a local llama.cpp/GGUF inference engine inside the app process (vendored native code, pinned upstream commit in `third_party/llama.cpp/VERSION.txt`); otherwise a deterministic built-in cleanup pass runs. Corrected text is written back only to the same focused field via accessibility actions. Field text is never sent to a network service, and the correction model itself is a user-initiated, checksum-verified download.

## Supply chain

- Model archives are fetched over HTTPS only after an explicit user action and are verified against a SHA-256 recorded in the catalog and `THIRD_PARTY_NOTICES.md` before they are stored or marked prepared.
- The prebuilt sherpa-onnx AAR (the most security-sensitive binary: all audio flows through it) is downloaded by the build from a pinned release URL and fails the build on checksum mismatch.
- The vendored llama.cpp/ggml sources are pinned to an upstream commit and recorded with a provenance verification note in `third_party/llama.cpp/VERSION.txt`.
