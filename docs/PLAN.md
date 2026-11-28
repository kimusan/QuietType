# QuietType — Living Implementation Plan

> **This document is the single source of truth for ongoing work.**
> It must be updated **every time** work on the repo changes the state of any item:
> after starting an item set its status to `in-progress`; after finishing set `done`
> (with commit hash + date); if an item is dropped or changed, log it in the
> Decision Log. Never let this file drift from reality — its entire purpose is
> that a fresh AI (or human) can take over with zero context.

**Created:** 2026-11-27
**Last updated:** 2026-11-28 (Phase 0 complete: `3bbd864`…`ed07030`; P1.1 `8c2e221`, P1.2 `00f48ef`, P1.3 `57183b9`, P1.4 `0011a25`+`30ff321`, P1.5 `a0deef2`; P2.0 `3eb0f5c`, P4.1 `dce37ea`, P4.4 `a5444a1`, P4.5 `8367934`, P4.6 done `1455888`+`39203d2`+`07bda78` (instrumented smoke test deferred, see item), P4.7 done `63efe78`+`186667d`; P1.6 remains blocked — no device on this host)
**Review report feeding this plan:** `docs/REVIEW-2026-11-27.md` (five-track audit: architecture, performance, UX, models, privacy/security)
**Baseline commit:** `ee8a09e` — the original audit's file:line references were verified against this commit.

---

## 1. How to take over (READ THIS FIRST)

1. Read this file top to bottom, then `docs/REVIEW-2026-11-27.md` for the full evidence behind each item.
2. Verify the baseline: `git log --oneline -5` — if HEAD has moved past the commits recorded here, re-read the "Last updated" entries and diff what changed since.
3. Build and test before touching anything: `./gradlew testDebugUnitTest lintDebug assembleDebug`.
4. Pick the first non-`done` item in the highest-priority phase that is not blocked (see §3 order and each item's *Depends on*).
5. **After every work session, update this file** (statuses, findings, new gotchas, Decision Log) and commit it together with the code change — a plan that lags the code is worse than no plan.

### Environment notes (verified 2026-11-28)
- Linux (WSL) host, project at `/home/kschulz/repo/github/QuietType`. JDK 17+, Android SDK at `/home/kschulz/android-sdk` (wired via git-ignored `local.properties`).
- **Disk pressure**: the root filesystem filled up completely on 2026-11-28 (Gradle dist failed to unzip). Freed ~13 GB by deleting regenerable caches only (`~/.cache/pip`, `~/.cache/uv`, `~/.npm/_cacache`). If "No space left on device" recurs, check `du -sh /home/kschulz/.local/share/*` (nvim/fonts backups are large but are user data — do not delete without asking).
- **SDK component naming**: this sdkmanager (v12) lists platforms as `platforms;android-37.0` etc. — plain `platforms;android-37` does not exist. Installed: platform 37.0, build-tools 36.0.0, NDK 28.2.13676358 (pinned by `llama-android/build.gradle.kts`).
- The first full build takes ~4 minutes (native llama.cpp compile via CMake). Subsequent Kotlin-only builds are seconds.
- Web research quirks on this host: `webfetch` works for huggingface.co; direct `curl` to github.com is blocked by the Zscaler proxy, but `api.github.com` works via `curl`.
- Build stack is current as of Nov 2026: AGP 9.2.1, Kotlin 2.4.0, Compose BOM 2026.06.00, minSdk 26, targetSdk 37, arm64 via llama module only (app module has **no** abiFilters yet — see item P4.4).
- No CI exists yet (item P4.5).
- **No Android device can be attached to this host** (corporate restrictions; owner-confirmed 2026-11-28). There is no adb path, no emulator on arm, and no instrumented-test option here. All on-device validation — P1.6, the benchmark measurements (P2.x), and every "verify on device" note — is **owner-executed on a separate device**; this machine can only produce the build and the checklist. Never plan work that requires `adb` from this host.

### Project constraints (do not violate)
- **Privacy-first, on-device**: no telemetry, no analytics SDKs, no crash reporters, no logging of transcripts/audio ever. All ASR and correction stays local.
- Network access is limited to explicit user-initiated model downloads over HTTPS with SHA-256 verification (see `ModelArtifactInstaller.kt`).
- Keep the sherpa-onnx runtime pinned (currently v1.13.3 AAR, committed at `app/libs/sherpa-onnx-1.13.3.aar`) until item P2.5 deliberately upgrades it.
- Danish + English are the primary languages; owner is Danish.
- Test discipline: `./gradlew testDebugUnitTest` must stay green; add tests for new pure logic (the existing suite is JVM-only, JUnit 4, no mocking framework, no Robolectric yet — item P4.6).

---

## 2. Status legend

| Status | Meaning |
|---|---|
| `todo` | Not started |
| `in-progress` | Someone is working on it — check the Decision Log for who/what |
| `blocked` | Waiting on a dependency listed on the item |
| `done` | Complete — commit hash recorded |
| `won't-do` | Deliberately dropped — reason in Decision Log |

---

## 3. Work items

Phases are ordered by priority; within a phase, items are ordered by dependency/impact. Phase 4 items may be interleaved with any other work.

### Phase 0 — Correctness, security & measurement (do first; days of work) — **COMPLETE 2026-11-28**

**P0.1 — Fix the stop path** — `done` (`3bbd864`, 2026-11-28)
- **Problem:** Both callers stop the recording service with `stopService(intent)` (`QuietTypeAccessibilityService.kt:510`, `MainActivity.kt:209`), which never delivers the `ActionStop` intent to `onStartCommand`. The entire graceful-stop machinery (`QuietTypeRecordingService.kt:42-49`, `RecordingSessionLifecycle.kt`) is dead code in production. Every stop is a hard `onDestroy` with `recordingThread.join(3_000)` (`QuietTypeRecordingService.kt:293`) — a final decode longer than 3 s either gets killed or the thread outlives the service and broadcasts into a destroyed context.
- **Change:** Use `startService(...)`/`ContextCompat.startForegroundService(...)` with `QuietTypeRecordingService.stopIntent(this)` from both callers so `ActionStop` is delivered; the worker then calls `stopSelf()` after broadcasting the final transcript. Remove or repurpose the join-teardown.
- **Acceptance:** Stopping a long dictation still produces the final transcript broadcast; `RecordingSessionLifecycle` logic actually executes; unit test covering stop-intent handling exists (may require extracting the decision logic).
- **Depends on:** none. **Risk:** low.

**P0.2 — Replace transcript broadcasts with in-process events** — `done` (`890086b`, 2026-11-28)
- **Problem:** Transcripts travel via implicit action + `setPackage()` broadcast (`QuietTypeRecordingService.kt:323-330`) to a receiver registered with `ContextCompat.RECEIVER_NOT_EXPORTED` (`QuietTypeAccessibilityService.kt:92-101`). On Android 8–12 (minSdk is 26) the platform ignores the NOT_EXPORTED flag, so any installed app can spoof a transcript broadcast and get arbitrary text inserted into the victim's focused field. Also: broadcasts are the "stringly-typed" seam behind the three-sources-of-truth state problem.
- **Change:** Replace with an explicit in-process listener (e.g., a process-scoped `DictationSessionBus` singleton holding a `StateFlow`/listener list that the recording service publishes to and the accessibility service + UI subscribe to). Interim hardening if the full refactor is deferred: explicit `Intent.setClass(...)` + a signature permission on the receiver.
- **Acceptance:** No implicit broadcast carries transcripts; spoofing from another app is impossible on API 26+; `DictationTranscriptContract` actions are gone or explicitly-delivered only.
- **Depends on:** none (but design the event types together with P0.3). **Risk:** low-medium (touches both services).

**P0.3 — Single session-state owner** — `done` (`4b24ff1`, 2026-11-28)
- **Problem:** Three unsynchronized "is recording" truths: `MainActivity.dictationState.isRecording` (local-only, fed by a **fake stub transcript** `"QuietType dictation test"` from `DictationSessionReducer`, `DictationSession.kt:27-49`), `QuietTypeAccessibilityService.isDictationRecording` (optimistically `true` at `startDictationRecording`, `:486-506` — stays `true` forever if the service instantly `stopSelf()`s due to missing model), `QuietTypeRecordingService.keepRecording` (atomic).
- **Change:** Recording service becomes the single owner; it emits lifecycle events `STARTED / FAILED(reason) / PROCESSING / FINISHED(transcript)` over the bus from P0.2. Accessibility service and MainActivity observe. Overlay shows a real error state (not stuck "● Listening") on `FAILED`. Delete the `DictationSessionReducer` stub and wire the in-app test field to real events.
- **Acceptance:** With no prepared model, tapping the mic shows an error and returns the overlay to idle; the in-app "latest dictation output" shows real transcripts; only the recording service decides state.
- **Depends on:** P0.2. **Risk:** medium (UI rewiring).

**P0.4 — Latency instrumentation** — `done` (`ed07030`, 2026-11-28)
- **Problem:** Zero measurement exists. Every perf constant (2 s decode cadence `QuietTypeRecordingService.kt:120-121`, 60 s cap `RecordingBufferPolicy.kt:4`, 2-thread cap `SherpaRuntimeConfig.kt:38`) is an unmeasured guess. No `Trace` tags, no timing logs.
- **Change:** Add a tiny `SessionMetrics` helper (debug-build-only logging; **never log transcript content**, only timings/counts): model-load ms, mic-open ms, first-decode-first-token ms, decode-duration vs audio-duration (RTF) per decode, insert ms, per session. Optionally `Trace.beginSection` around the hot stages.
- **Acceptance:** A debug build dictation prints one structured timing line per session; timings survive into a benchmark notes file (see P2.0).
- **Depends on:** none. **Risk:** trivial.

**P0.5 — Fix worker-thread `!!` NPE** — `done` (`3f226ac`, 2026-11-28) — implemented together with the broader "resolve model/settings once per session" refactor; both loops now receive the model and settings as parameters.
- **Problem:** `QuietTypeRecordingService.kt:158` does `modelById(settingsStore.load().selectedModelId)!!` on the worker thread; if the selected model changed between the precheck (`:73`) and here, it throws NPE with a cryptic error instead of the graceful path used at `:108`.
- **Change:** Load settings/model once in `startRecognitionSession` and pass them into the loop functions.
- **Acceptance:** Changing the selected model mid-start never crashes; graceful error instead.
- **Depends on:** none. **Risk:** trivial.

### Phase 1 — Perceived latency (1–2 weeks; the "make it fast" core)

**P1.1 — Open the mic before the model loads (ring-buffer replay)** — `done` (`8c2e221`, 2026-11-28)
- **Problem:** Recognizer construction (`:109-116` offline, `:155-161` streaming) happens *before* `AudioRecord` opens (`:168`, `:231-249`), so all speech during model load (est. 0.5–3 s for the ~465 MB int8 model — verify with P0.4) is silently lost. This is the single biggest perceived-latency defect.
- **Change:** In `onStartCommand`, immediately open `AudioRecord` and start a reader thread filling a ring buffer (sized ≥ 5 s). Once the recognizer is constructed, replay buffered PCM into it, then continue live. Watch the `RECORD_AUDIO` permission gate and foreground-service start order (notification must be posted within the ANR window).
- **Acceptance:** Words spoken immediately at tap time appear in the transcript; P0.4 metrics show mic-open → model-ready gap covered.
- **Depends on:** P0.4 (to verify). **Risk:** low-medium (buffer management; ordering vs foreground-service requirements).
- **Implementation notes:** New `EarlyMicrophoneCapture` (own reader thread, `BoundedChunkBuffer` drop-oldest, 10 s cap, JVM-tested) opens the mic in `startRecognitionSession` before the worker thread spawns; `recorder` is set immediately so the stop path keeps working; `SessionStarted` is published at mic-open time (UI shows Listening while the model loads). Each loop calls `stopReader()`, takes over the still-open `AudioRecord`, and replays buffered audio (offline: seeded into the chunk list under the `RecordingBufferPolicy` 60 s cap; streaming: fed into the stream before live reads). The offline `recordHeldAudio` owns and releases the handed-over recorder in its `finally`; loop `finally`s call `earlyCapture.release()`, which is idempotent. A mic-open failure now publishes `SessionFailed` immediately instead of only surfacing after model load.

**P1.2 — Model residency with idle eviction** — `done` (`00f48ef`, 2026-11-28)
- **Problem:** The recognizer is constructed per dictation and released in `finally` (`:140`, `:211-212`); zero residency. The process stays warm (a11y service) but the model is re-mmapped every time.
- **Change:** Process-scoped recognizer holder (e.g., owned by the application/a singleton created by the recording service). Keep the recognizer alive across dictations; evict after N idle minutes (start with 5) and on memory pressure (`onTrimMemory`); release on model switch/delete. Sizeable RAM (~0.5 GB for Parakeet-class int8) — must be measured on a real device (P0.4) and the eviction delay tuned.
- **Acceptance:** Second consecutive dictation starts with ~0 ms model-load in metrics; idle eviction frees memory (verify via dumpsys meminfo).
- **Depends on:** P0.4, P1.1 (ordering). **Risk:** medium (RAM on low-end devices; native release semantics).
- **Implementation notes:** New `RecognizerResidency` (7 JVM tests, injectable scheduler): single-slot cache — at most ONE recognizer resident to bound RAM. Key = `model.id|whisperLanguage` (offline) / `model.id` (streaming); a key mismatch on acquire releases the stale entry immediately (handles model switch). Eviction: 5-min idle timer (main-looper Handler), `registerComponentCallbacks` on the application context at `TRIM_MEMORY_RUNNING_CRITICAL`/`onLowMemory`, and explicit `evictAll()` from MainActivity on model delete and on dictation-model (re)install success (files change under a resident recognizer). Recognizers are retained only after a *clean* session; any exception releases immediately. On cache hit, `metrics.modelLoadMs` stays 0 → summary prints `load=n/a`, making residency directly visible in debug metrics. **Still to verify on device:** actual RAM held, eviction timer tuning, and that native `release()` from the main thread (idle eviction) is safe — it currently only ever ran on the worker thread.

**P1.3 — Split audio-read and decode threads** — `done` (`57183b9`, 2026-11-28)
- **Problem:** One thread (`QuietTypeSherpaRecognition`, `:86-100`) runs the AudioRecord read loop *and* offline decodes. The ring buffer holds only ~100–200 ms (`minBufferSize` coerced to ≥3200 bytes, `:163-167, 226-230`), so any decode slower than that silently drops mic audio. Structural backpressure flaw.
- **Change:** Reader thread → bounded `BlockingQueue`/channel → decoder thread(s). Drop-oldest policy on overflow with a counter in metrics. Set `Process.setThreadPriority(THREAD_PRIORITY_URGENT_AUDIO)` on the reader. Consider a partial wakelock for long dictations.
- **Acceptance:** Zero dropped-frame counters during a 60 s live dictation on a mid-range device; decode duration no longer bounded by audio integrity.
- **Depends on:** P1.1 (reader restructure). **Risk:** medium (introduces concurrency into a single-threaded design; needs careful cancellation).
- **Implementation notes:** Built on P1.1's reader instead of a new thread: `EarlyMicrophoneCapture`'s reader now runs the **entire session** at `THREAD_PRIORITY_URGENT_AUDIO`, feeding a new `BoundedAudioQueue` (bounded drop-oldest, blocking `poll(timeout)`, `close()` = session-end signal; 7 JVM tests incl. blocking and close semantics). Both loops became pure consumers — no `AudioRecord` handling remains in the recognition loops; load-phase audio is simply first in the queue, so the explicit replay/seed code from P1.1 was deleted. Session end: loop exits on `keepRecording=false` → `stopReader()` (joins reader, closes queue) → drain remaining chunks so the utterance tail is kept. Drop-oldest losses are counted and surfaced as `dropped=` in the metrics summary (`dropped=n/a` = none). Offline cap-hit still stops the session cleanly. **Wakelock not added** (foreground service + screen-on usage assumed) — revisit if users report screen-off truncation. **Still to verify on device:** `dropped=` stays `n/a` through a 60 s live dictation on a mid-range device.

**P1.4 — Incremental offline live decode; then default live insertion ON** — `done` (`0011a25` + `30ff321`, 2026-11-28)
- **Problem:** Every 2 s the live path re-decodes the **entire** accumulated buffer into a fresh `OfflineStream` (`:266-275`, `:299-311`) — O(T²) total; at the 60 s cap that's ~30 full re-decodes. Then the final decode re-decodes everything once more (`:134`). And with `liveSentenceInsertionEnabled = false` (default, `AppSettings.kt:64`), *nothing* appears until that final full decode.
- **Change:** (a) For partials, decode only audio since the last committed segment (Parakeet TDT is chunk-friendly) or a sliding window (last 8–10 s); keep one full decode for the final pass only, or reuse the last full decode + tail delta. (b) Validate stitching with `LiveTranscriptSegmenter`/`OfflineLiveTranscriptCoordinator` tests (no double-commit, no lost words at boundaries). (c) Flip `liveSentenceInsertionEnabled` default to `true` once (a)/(b) hold on device.
- **Acceptance:** Decode work per interval is O(new audio); unit tests cover segment stitching; default UX shows text while speaking; final wait is short (tail only).
- **Depends on:** P1.3 (decode off the read thread), P0.4 (tuning). **Risk:** medium (segment-boundary text quality; needs device validation).
- **Implementation notes:** New `IncrementalLiveTranscriptTracker` (6 JVM tests): region-based commits — a live decode covers only `[regionStart .. now]` where regionStart advances as text is committed; at a 10 s region cap the remaining text is force-committed and a fresh region starts at the current audio end (bounding window size; **v1 tradeoff**: the word spoken at a force-commit boundary can be split — only affects dictations > 10 s). The final decode now covers only the tail region (`chunksFrom(tailStart)`), so the final wait is O(uncommitted audio). `OfflineLiveTranscriptCoordinator` became dead code and was deleted (its behavior is covered by the segmenter + tracker tests). New `DictationSessionEvent.SessionEnded` (reducer + a11y listener + reducer test) ends sessions where every word was already committed live — previously that path would have hit the misleading "heard no speech" failure. Metrics now record the *window* audio length for live decodes, making O(new) visible via `liveRtf`. **(c) FLIPPED in `30ff321`:** the owner reviewed live insert and set two conditions for the flip — it must catch **newlines** (Parakeet transcribes short pauses as `\n`) and do **formatting postprocessing** like the final path. Both delivered in `30ff321`: newline commit boundaries in the segmenter with the trailing `\n` surviving all four stages (segmenter → `DictationTranscriptContract.cleanLiveTranscript` → `LiveInsertCoalescer` → `TextInsertionDraft`, no joining space across a line break anywhere), sentence-start capitalization for all-caps ASR output (incl. after `.`/`\n`), and `liveSentenceInsertionEnabled` default is now `true` (`AppSettings.default()`; codec decode falls back to defaults, so the flip covers everyone without stored prefs). **Still to verify on device:** live line breaks and capitalization render correctly in a real field.

**P1.5 — Fix the insertion path (toasts, throttle, settings cache, delta insert)** — `mostly done` (`a0deef2` + formatting via `30ff321`, 2026-11-28 — (a)–(c) done; (d) infeasible via a11y API, see notes)
- **Problem:** Every insertion (including each live segment) does: synchronous `findFocus` Binder call, reads the whole field text, whole-field `ACTION_SET_TEXT` + `ACTION_SET_SELECTION`, and fires a success Toast (`QuietTypeAccessibilityService.kt:403-457`, Toast at `:450`). Whole-field rewrites re-enter `onAccessibilityEvent` → full `settingsStore.load()` SharedPreferences decode on **every** event (`:131-134`; 19-key decode in `AppSettingsStore.kt:14-35`). No debounce anywhere.
- **Change:** (a) Remove per-segment success toasts (errors only, plus final-insert confirmation). (b) Coalesce live segments (≥250–500 ms or on segment completion). (c) Cache `AppSettings` in memory, invalidate on save (one store change; also fixes key duplication — see P4.2). (d) Move from whole-field rewrite toward delta insertion; keep whole-field as fallback. Verify no `TYPE_VIEW_TEXT_CHANGED` feedback loop remains.
- **Acceptance:** No toast storm during live dictation; no SharedPreferences reads per a11y event; long-field live insertion doesn't flicker/jank the target app.
- **Depends on:** P0.3 (state events) helps but not strictly required; can start with (a)–(c). **Risk:** low for (a)–(c), medium for (d).
- **Implementation notes:** (a) Success toast now fires only for final inserts (`recordHistory=true`); error toasts unchanged. (b) New `LiveInsertCoalescer` (5 JVM tests, injectable scheduler/insert): 400 ms coalescing; **terminal-event ordering is load-bearing** — FinalTranscript/SessionEnded/SessionFailed all flush pending live text *before* their own handling so no committed word is lost; `onDestroy` discards. (c) `AppSettingsStore` now memoizes decoded settings in a process-wide `@Volatile` companion field (all instances share one prefs file, so a per-instance cache would go stale across the a11y service / recording service / activity instances); `save()` refreshes it; `invalidateCache()` exposed for tests/external edits. (d) **Not implemented — AccessibilityNodeInfo has no insert/append action** (only whole-field `ACTION_SET_TEXT`); true delta insertion would require an IME or `InputConnection`, which an a11y service cannot obtain. Whole-field rewrite stays the mechanism; the coalescer in (b) bounds its frequency. **Still to verify on device:** no `TYPE_VIEW_CONTENT_CHANGED` feedback jank on long fields with live insertion on.

**P1.6 — Thread count, priority, and streaming-path completion** — `blocked` (needs a real arm64 device; **none can be attached to the dev host** — corporate restrictions, see §1 Environment notes. Owner must run the reproduction/validation on a separate device; everything up to that can be prepared host-side.)
- **Problem:** Offline decode capped at 2 threads (`SherpaRuntimeConfig.kt:38`) for a 0.6B model. Streaming path: `enableEndpoint = true` configured (`:136`) but `isEndpoint` never checked (state grows unboundedly); final streaming decode deliberately skipped due to a native abort during teardown (`:198-204`), so utterance tails can be missing.
- **Change:** Raise offline threads (start with 4, guided by P0.4 RTF measurements; mind thermals). Implement endpoint handling (on `isEndpoint` → commit segment, reset stream). Root-cause the sherpa teardown abort (repro case, sherpa-onnx issue if needed) and restore the final decode.
- **Acceptance:** RTF improves measurably; long streaming sessions don't degrade; streaming final transcripts include the utterance tail.
- **Depends on:** P0.4. **Risk:** medium (native crash investigation).

### Phase 2 — Model upgrades (benchmark-driven; overlap with Phase 1)

**P2.0 — On-device benchmark harness/notes** — `done` (`3eb0f5c`, 2026-11-28 — harness built; the measurements themselves are owner-executed on a device, §8)
- **Change:** A short documented procedure (plus optional scripted build variant) to record, per model: load time, RTF at 10/30/60 s, first-token latency, RAM. Results appended to `docs/BENCHMARKS.md` (create it). **All model-swap decisions below cite this file, not desktop WER tables.**
- **Depends on:** P0.4. **Risk:** none.
- **Implementation notes:** `docs/BENCHMARKS.md` created: summary-line field reference, per-model × duration procedure (cold load via force-stop, 10/30/60 s runs, RAM cross-check), results-table template. On-device readout without adb (dev host cannot attach a device — §1): new `SessionMetricsHistory` (debug-only in-process ring, 50 lines, 4 JVM tests) fed by the recording service's existing debug sink, surfaced in a new debug-only Settings card ("Session metrics") with Refresh/Copy/Clear — the owner copies summary lines off the device straight into BENCHMARKS.md. Summaries gained `pss=` (process PSS at session end, `Debug.getMemoryInfo()`, debug builds only, sampled after the retain/release decision so resident-recognizer RAM is captured) — the per-model RAM number for the table. Privacy unchanged: durations/counts/model names only.

**P2.1 — Default → Parakeet Ultra int8; add ekko-v1-tiny; demote Whisper tiny/base** — `todo`
- **Evidence (from `docs/REVIEW-2026-11-27.md` §2.5):** Current default Parakeet TDT v3 int8 = 30.44 mean WER on the RyeAI Danish leaderboard (updated 2026-11-26). Parakeet Ultra int8 (moondream/parakeet-ultra, CC-BY-4.0, 487 MB, pack already published on the sherpa-onnx asr-models release) = drop-in for the existing `OfflineTransducer` runtime, better Danish (FLEURS-da 14.31 vs 18.22), **native punctuation/casing**. ekko-v1-tiny (RyeAI, 129 MB int8 pack) = mean WER 12.14, far better than today's default at ~¼ size; lowercase-only output (pairs with existing correction pass or ekko-pnc). Whisper tiny/base = 96.57/132.57 mean WER on Danish — **unusable**.
- **Change:** Add Parakeet Ultra int8 as the multilingual default (verify URL + SHA-256 from the release); add ekko-v1-tiny as the compact profile default; remove or clearly demote Whisper tiny/base so a Danish-first user cannot reach them as a serious option. All entries get exact sizes and licenses surfaced (see P3.2).
- **Acceptance:** New default downloads, prepares, and dictates DA+EN; benchmarks recorded in `docs/BENCHMARKS.md`; Whisper no longer reachable from the Danish profile.
- **Depends on:** P2.0. **Risk:** medium (on-device RTF for Ultra unknown — benchmark before flipping default).

**P2.2 — Add silero-vad for endpointing/silence auto-stop** — `todo`
- **Problem:** No VAD exists anywhere (grep: zero hits). Toggle mode records up to 60 s of ambient room audio — a privacy issue — and there is no silence auto-stop.
- **Change:** Integrate silero-vad (v6, ~2 MB ONNX, available in the sherpa-onnx asr-models release; sherpa-onnx has a VAD API) to detect end-of-speech: auto-stop toggle-mode dictation after configurable silence, and optionally gate chunk boundaries in the offline live path.
- **Acceptance:** Toggle dictation stops itself after silence; no 60 s ambient recordings; setting exposed in Settings.
- **Depends on:** none technically; best after P1.3. **Risk:** medium (new native API usage).

**P2.3 — Evaluate edda-v0.2 (Danish-first profile) via whisper.cpp** — `todo` (bigger bet — decision point)
- **Evidence:** edda-v0.2 (alexandra-ai, Apache-2.0, 0.8B) = 8.58 mean WER Danish — best-in-class — but Danish-only, 30 s windows, and requires shipping a whisper.cpp runtime (upstream v1.9.6) that the app doesn't have.
- **Change (evaluation only first):** Prototype a whisper.cpp runtime module (mirroring the llama-android JNI module pattern) and benchmark edda-v0.2 on a real device. Decide on a "Danish-first" profile only if phone RTF is acceptable.
- **Depends on:** P2.0. **Risk:** high effort; unknown phone viability. **Owner decision required before major investment.**

**P2.4 — Correction model: keep SmolLM2-360M Q4_K_M; re-scope Fix** — `todo`
- **Evidence:** Parakeet Ultra emits punctuation/casing natively, making the LLM correction pass mostly redundant for that model. Qwen3-0.6B (thinking modes make 96-token budget awkward) and Gemma 3 270M (gated terms fail the license gate) are not clearly better.
- **Change:** Keep SmolLM2 for lowercase-output models (ekko). Consider RyeAI/ekko-pnc (tiny punctuation/casing model) as a cheaper alternative for ekko. Revisit after P2.1 device benchmarks.
- **Depends on:** P2.1. **Risk:** low.

**P2.5 — sherpa-onnx v1.13.3 → v2.x upgrade + QNN/HTP evaluation** — `todo`
- **Evidence:** Upstream is v2.0.3 (2026-11-22); v2.0.x added QNN HTP (Qualcomm NPU) support — the path to big-model latency on Snapdragon without more CPU threads.
- **Change:** Upgrade the AAR (coordinate with P4.1 so the new AAR is not re-committed to git), run the test suite + device smoke test, then evaluate QNN/HTP on a Snapdragon device.
- **Depends on:** P4.1 (ideally), P2.0. **Risk:** medium-high (major-version native runtime).

### Phase 3 — UX completeness (weeks; mostly independent)

**P3.1 — Never lose a transcript (clipboard fallback + verification)** — `todo`
- **Problem:** Any insertion failure (focus lost during multi-second final decode, webviews, custom editors, split-screen wrong-window) silently discards the transcript (`QuietTypeAccessibilityService.kt:405-408, 452`). No clipboard fallback exists anywhere.
- **Change:** On insertion failure offer clipboard copy ("Couldn't insert — copy instead?"); after `ACTION_SET_TEXT`, read back and verify, retry once, then clipboard. Keep sensitive-field blocking intact.
- **Acceptance:** No reachable path silently destroys a transcript.
- **Depends on:** none. **Risk:** low.

**P3.2 — Download ergonomics** — `todo`
- **Problem:** Onboarding hard-blocks "Finish setup" on a 465 MB download (no later/cancel; `OnboardingFlow.kt:87-91`, copy even contradicts the real default); switching a language profile silently auto-starts a 100–465 MB fetch (`MainActivity.kt:111-119`); no metered check, no cancel/resume; archives are kept after extraction (~930 MB total for Parakeet while UI claims ~465 MB, `ModelArtifactInstaller.kt:127-146`); model licenses are never shown despite PRIVACY.md:32 requiring it.
- **Change:** Confirmation dialog (size + license + host) for all downloads including auto-starts; metered-network check; cancel; resume or restart-with-cleanup; delete archive after successful extraction + show real per-model/total storage; "set up later" onboarding path defaulting to the small model (ekko, after P2.1); show license + licenseUrl on every model card.
- **Acceptance:** No download starts without explicit size-aware confirmation; storage numbers are truthful; onboarding can finish without a large download.
- **Depends on:** P2.1 (for the small default). **Risk:** low-medium.

**P3.3 — Non-destructive Fix** — `todo`
- **Problem:** With no selection, Fix corrects the **whole field** and the deterministic fallback applies `sentenceCase` (lowercases everything, re-capitalizes first letter — "Kim Schulz" → "Kim schulz", `TextCorrectionDraft.kt:68-73`, `QuickCorrectionPolicy.kt:41-44`). Fix is hidden until a correction model is selected (defaults off; no explanation). Fix and live insertion can both `ACTION_SET_TEXT` concurrently (`isCorrectionRunning` only changes a label).
- **Change:** Fix defaults to the last dictated segment (or selection) only; never `sentenceCase` user-written text; show Fix always (deterministic mode) with honest copy; mutually exclude Fix vs live insertion.
- **Acceptance:** Fix on a field with names/acronyms preserves them; Fix visible on fresh install.
- **Depends on:** none. **Risk:** low.

**P3.4 — Feedback fidelity** — `todo`
- **Problem:** "Processing"/"Fixing" use the same color as idle (`QuietTypeAccessibilityService.kt:610-615`); no haptics anywhere; sensitive-field substring matching has false positives ("pin" matches "shipping"/"spinner"/"opinion", `FocusedFieldSensitivity.kt:37-38`) and the mic then silently vanishes (`hideReason` never surfaced, `FocusedFieldDetector.kt:116-117`); `POST_NOTIFICATIONS` never requested at runtime; recording notification has no Stop action; sensitive terms are English-only.
- **Change:** Distinct colors for Processing/Fixing; haptics on record start/stop/failure (docs already promise it); word-boundary sensitive matching + surface hide-reason; Danish sensitive terms; request POST_NOTIFICATIONS in onboarding; add Stop action to the recording notification.
- **Acceptance:** States distinguishable at a glance and for color-blind users; no silent mic disappearance without explanation.
- **Depends on:** none. **Risk:** low.

**P3.5 — Voice punctuation + cancel/discard** — `todo`
- **Problem:** All ASR output is unpunctuated; the only remedy is the (currently destructive) Fix. There is no way to discard a bad dictation — release always inserts.
- **Change:** Voice commands ("comma", "period", "new line" + Danish equivalents "komma", "punktum", "ny linje") in post-processing; basic auto-punctuation for models without native punctuation; a cancel gesture (e.g., drag the mic to a discard zone while holding) that drops the buffer without processing.
- **Depends on:** none. **Risk:** low-medium.

**P3.6 — IME fallback mode (biggest bet)** — `todo`
- **Problem:** Accessibility `ACTION_SET_TEXT` fails on webviews, custom editors, terminals, and split-screen edge cases; an `InputMethodService` fallback is planned in `docs/ARCHITECTURE.md:40-56` but unimplemented. Also the Play Store policy hedge.
- **Change:** Build the minimal QuietType IME (mic button + status), using `InputConnection.commitText`/`setComposingText`; offer per-app switching ("Switch to QuietType keyboard for this app?") when accessibility insertion fails.
- **Depends on:** P0.3 (session events), P3.1 (failure detection). **Risk:** high effort. **Owner decision required before starting.**

**P3.7 — Hardware push-to-talk + per-app profiles + collapsed overlay** — `todo` (backlog)
- BT-headset push-to-talk (MediaSession/KeyEvent); per-app language profile defaults (extend the existing `HiddenFieldTarget` infrastructure); collapsed overlay mode (mic-only dot) and IME-inset-aware default placement (currently fixed offsets, `OverlayPlacement.kt:9-12`).

### Phase 4 — Code & repo health (interleave with anything)

**P4.1 — Move the 57 MB sherpa AAR out of git** — `done` (`dce37ea`, 2026-11-28)
- **Problem:** `app/libs/sherpa-onnx-1.13.3.aar` (57 MB) is git-tracked; every runtime upgrade permanently bloats history. No checksum recorded anywhere (security-relevant binary — mic + all audio flow through it).
- **Change:** Gradle download task fetching the pinned release AAR with SHA-256 verification (matching the project's own download policy); record checksum in `THIRD_PARTY_NOTICES.md`; stop committing the AAR (history rewrite is a separate owner decision — at minimum stop growing it; coordinate with P2.5).
- **Risk:** low. **Note:** git history rewrite decision → owner.
- **Implementation notes:** New `downloadSherpaAar` task in `app/build.gradle.kts`: downloads `v1.13.3/sherpa-onnx-1.13.3.aar` from the pinned GitHub release URL to a temp file, verifies SHA-256 (`243ad797…`, confirmed identical to the upstream release-asset digest via the GitHub API and to the previously committed copy), and atomically renames on success; a present-and-verified file short-circuits (task goes UP-TO-DATE). The AAR dependency is `files(...).builtBy(downloadSherpaAar)`, so compile/lint/unit tests order the download automatically — no preBuild hook. `app/libs/*.aar` git-ignored; the committed copy removed with `git rm --cached` (the 57 MB remains in *history* — §5 Q2 still open). Checksum + pinned URL recorded in `THIRD_PARTY_NOTICES.md`. End-to-end verified on this host: AAR moved away → task downloaded + verified → full gate green. Note: a fresh clone now needs GitHub access (or a manually placed, checksum-matching `app/libs/sherpa-onnx-1.13.3.aar`) for the first build.

**P4.2 — Split `ui/QuietTypeApp.kt` (1,439 lines) + extract OverlayViewController** — `todo`
- Five screens + nav + helpers in one file; `QuietTypeHomeScreen` takes 24 parameters; `QuietTypeAccessibilityService.kt` (702 lines) builds overlay views inline with `getChildAt(n)` magic indices (`:256,260`). Split into `ui/screens/…`, introduce `UiState`/events; extract `OverlayViewController` holding direct view refs.
- **Depends on:** P0.3 (events shape the UiState). **Risk:** medium (large refactor, low behavioral risk).

**P4.3 — Coroutines + minimal DI + deduplication** — `todo`
- No coroutines anywhere; downloads and correction run on raw `Thread{}` without lifecycle (leak on rotation; double-Fix spawns two threads). `ModelCatalog.default()` rebuilt from ~15 call sites including in composition; `MainActivity.kt:402-419` maps a GGUF to `ModelRuntimeKind.WhisperCpp` (lying adapter); two ~90-line duplicated download flows; `AudioRecord` setup duplicated; notification logic duplicated; mic-permission check ×3; settings keys defined twice (`AppSettingsStore.kt:47-64` vs `AppSettingsCodec.kt:83-100`).
- **Change:** lifecycle/service-scoped `CoroutineScope(Dispatchers.IO)` + `SupervisorJob`; one cancellable `ModelDownloadCoordinator`; tiny manual `AppGraph` (catalog, stores, installer, pipeline) constructed once; `ArtifactDescriptor` to kill the lying adapter; single `AppSettingsKeys` (fold into P1.5c settings cache).
- **Risk:** medium.

**P4.4 — Build hygiene** — `done` (`a5444a1`, 2026-11-28)
- Add `abiFilters arm64-v8a` (or splits) to the app module; populate `proguard-rules.pro` (verify JNI names survive R8); add lint config (ktlint/detekt optional).
- **Implementation notes:** `abiFilters arm64-v8a` in the app module's `defaultConfig.ndk` — both APKs now package only arm64 (the AAR's armeabi-v7a/x86/x86_64 libs can never load alongside the arm64-only llama module). `proguard-rules.pro` keeps `com.k2fsa.sherpa.onnx.**` and `dk.schulz.quiettype.llama.**` for their JNI runtimes; **verified in the release `mapping.txt`**: all 123 sherpa classes and the bridge map to themselves. `assembleRelease` (unsigned, minified) now succeeds — debug 54 MB / release 42 MB. ktlint/detekt deliberately skipped (optional per item; `lintDebug` already gates). **Still to verify on device:** the *release* build actually completes a dictation (R8 mapping proves names survive, not that runtime lookups succeed) — added to §8.

**P4.5 — CI** — `done` (`8367934`, 2026-11-28 — **first run validated**: run `46183017173` on `58022f1` passed first try in ~6m17s incl. SDK/NDK provisioning + native llama build; debug APK artifact uploaded, sideload-ready)
- GitHub Actions: `./gradlew testDebugUnitTest lintDebug assembleDebug` + the AAR checksum check from P4.1. Keep it dependency-light (SDK setup is the only hassle).
- **Implementation notes:** `.github/workflows/ci.yml`: push (main) + PR triggers, `ubuntu-latest`, JDK 17 (temurin), `android-actions/setup-android@v4` + `yes | sdkmanager --licenses` (AGP auto-installs the pinned platform/build-tools/NDK 28.2.13676358 for the llama native build), `gradle/actions/setup-gradle@v6` caching, then the full gate with `--stacktrace`. The P4.1 checksum check needs no separate step — `downloadSherpaAar` runs inside the build and fails the job on mismatch. Debug APK uploaded as a 14-day artifact (sideload-ready for the §8 device checklist). Local pre-flight verified: project configures/builds with SDK via `ANDROID_HOME` only (no `local.properties`, as on a fresh runner), and `sdkmanager --licenses` exits 0 on v12. **Validated end-to-end 2026-11-28:** all commits pushed to origin (`ee8a09e..58022f1`, owner-approved — the 57 MB AAR is now in the pushed history; §5 Q2 rewrite still possible via force-push) and the first run passed with the artifact attached. The §8 device checklist can now start from a CI-built APK instead of a local build.

**P4.6 — Delete dead code; add missing tests** — `done` (`1455888` + `39203d2` + `07bda78`, 2026-11-28 — deletions, Robolectric round-trips, version unification, strings migration; only the instrumented smoke test is deferred, below)
- Delete: ~~`QuietTypeStatusScreen`/`OverlayPreviewCard`~~, ~~`AppConfig.kt`~~, ~~`ModelDownloadPlan`/`ModelArtifactVerifier`~~, ~~`shouldStartOnPermissionGrant()`~~, ~~`RecordingSessionLifecycle.shouldBroadcastProcessingFalseOnTerminalState`~~ — all removed in `1455888` (with their tests; 236 net lines deleted). ~~`DictationTranscriptContract` duplicate `clean*` functions~~ (no longer duplicates — `cleanLiveTranscript` deliberately preserves trailing newlines since `30ff321`) and ~~`OfflineLiveTranscriptCoordinator` wrapper~~ (already deleted in `0011a25`).
- Add: ~~Robolectric round-trips for `AppSettingsStore`/`DictationHistoryStore`~~ (done in `39203d2`: 7 tests — defaults, round-trip, process-cache visibility, codec-hostile chars, policy gating, delete, 25-entry cap); ~~the session-event contract from P0.2/P0.3~~ (already covered by `DictationSessionTest`, verified 2026-11-28). ~~(a) migrate hardcoded UI strings to `strings.xml`~~ — done in `07bda78` (English-only baseline per §5 Q4): all user-visible copy now lives in `strings.xml`, including service-built strings (toasts, notifications, failure reasons, notification channels) and onboarding copy carried as `@StringRes` ids through pure-JVM code; block-reason toasts show readable phrases instead of raw enum names (needed two mappings — `TextInsertionBlockReason` and `TextCorrectionBlockReason` are separate enums). **Deliberately left English (post-refactor i18n sweep):** data-layer strings — `ModelCatalog`/`CorrectionModelCatalog` names+descriptions, `ModelDownloadPolicy`/`ModelArtifactInstaller` reasons, `ModelDownloadProgress.label`, `WhisperPreferredLanguage.displayName`, `OverlayColorPreset.displayName`, `HiddenFieldTargetScope.label`, clipboard clip labels ("QuietType dictation"/"QuietType session metrics"). (b) One instrumented smoke test of the accessibility insertion path — **deferred** (needs an emulator/device path that neither this host (no device, §1) nor CI (ubuntu runner, no emulator job) currently has); revisit when a device is available or as a CI emulator job if ever wanted. Not counted against P4.6 `done`.
- Version string: ~~unify (was in 3 places)~~ — `AppConfig` copy deleted in `1455888`, About screen now reads `BuildConfig.VERSION_NAME` (`39203d2`); `app/build.gradle.kts` is the single source.

**P4.7 — Docs & notices** — `done` (`63efe78` + `186667d`, 2026-11-28)
- ~~Complete `THIRD_PARTY_NOTICES.md`~~ (missing entries added in `186667d`: Whisper tiny/base rows, SmolLM2 GGUF correction-model table, vendored llama.cpp/ggml MIT section). ~~Record the vendored llama.cpp upstream commit~~ (`third_party/llama.cpp/VERSION.txt`: upstream `d1b34251bc57b696a5c91968069f8a0e6be13ef4`, 2026-06-28, ggml 0.15.3 — pinned by binary-searching upstream history: sampled vendored files are byte-identical to that commit, the next change to any vendored path was `8c146a83` on 2026-06-29 and is absent from the vendored tree; provenance note included in the file). ~~Update `docs/THREAT_MODEL.md`~~ (now describes the real a11y event surface — metadata-only focus detection on 7 focus/window event types with **no throttling today** (noted honestly), field text read only on explicit insertion/Fix; the removed Android 8–12 broadcast-spoofing vector; the Fix→local-LLM data flow; supply-chain pins). ~~Fix `OnboardingFlow` model-step copy~~ (called the 465 MB Parakeet default "compact" — now "multilingual Parakeet model that also covers Danish"; lives in `strings.xml` since `07bda78`). ~~Fix stale "later" copy in Settings~~ (tap-to-toggle now "applies immediately" — it works live). ~~`offlineOnly` gate-or-rename~~ — **owner decision 2026-11-28: rename, don't gate**: `offlineOnly` → `localDictationOnly` (label "Dictation never leaves this device", body states there is no cloud ASR and network is only explicit downloads) across settings/codec/policy/UI/tests in `63efe78`; behavior unchanged (it never gated downloads — it is the user's local-only stance, dictation is always local). Also fixed stale "final transcript broadcasts" wording in `PRIVACY.md`/`README.md` (in-process bus since `890086b`) and the old setting name in `PRIVACY.md` §Local preferences.

---

## 4. Decision Log (append-only; newest first)

| Date | Decision | Rationale |
|---|---|---|
| 2026-11-28 | Live insert must catch newlines and apply formatting postprocessing; with both in place it is ON by default (`30ff321`). Newline = commit boundary in the segmenter; trailing `\n` preserved through contract/coalescer/`TextInsertionDraft` (no joining space across a line break); all-caps ASR text gets sentence-start capitalization incl. after `.`/`\n`. | Owner found the pre-flip live mode unacceptable: it dropped the `\n` Parakeet emits on short pauses and inserted unformatted text. Once the live path matches the final path's formatting, defaulting it on gives the perceived-latency win P1.4 was built for. |
| 2026-11-28 | `offlineOnly` renamed to `localDictationOnly` ("Dictation never leaves this device") instead of making it gate downloads. | Owner decision (option "rename"): dictation is always local — there is no cloud path to switch off — so a gate would be dead UI; the renamed toggle states the guarantee honestly and never blocked explicit model downloads. Persisted key changed (pre-release, no migration). |
| 2026-11-28 | UI language: English-only strings.xml baseline for the migration (`07bda78`); Danish (and maybe more) after the P4.2/P4.3 refactors. | Owner decision (§5 Q4). Doing the resource migration now makes translations a drop-in `values-da/strings.xml` later; data-layer strings stay English until a post-refactor i18n sweep. |
| 2026-11-28 | P1.1: the early-capture reader stops via a flag + 20-empty-read guard, then the recognition loop takes over the *same* `AudioRecord`; buffered audio is replayed (offline: seeded under the 60 s `RecordingBufferPolicy` cap; streaming: fed into the stream first). `SessionStarted` is published at mic-open, not model-ready. | Keeps exactly one open `AudioRecord` per session (no reopen gap or permission re-check), makes the UI show "Listening" during model load, and reuses the existing duration cap instead of inventing a second policy. |
| 2026-11-28 | Instrumentation emits only durations/counts/model names, sink installed in `onCreate` when `BuildConfig.DEBUG` only. | Project has zero-logging privacy posture; metrics must never carry transcript/audio content, and release builds must stay silent. |
| 2026-11-28 | Blank final transcripts publish `SessionFailed("no speech")` instead of being dropped silently. | Found while wiring P0.3: `cleanFinalTranscript` returning null meant no terminal event was ever sent, leaving the overlay stuck in "⏳ Thinking" — the same stuck-state class P0.3 was meant to kill. |
| 2026-11-28 | Commit split technique when two plan steps touch the same file: snapshot combined state to /tmp, `git checkout --` the file, apply the smaller step alone, build, commit, restore snapshot, build, commit. | User requires one conventional commit per plan step; interleaved edits in one file otherwise force squashing steps. |
| 2026-11-27 | Plan created from the five-track review (`docs/REVIEW-2026-11-27.md`). No code changes yet. | Owner asked for a detailed, continuously-maintained plan so any AI can take over at any time. |
| 2026-11-27 | Transcript transport: in-process event bus, not broadcasts (P0.2). | Fixes Android 8–12 spoofing (verified: `RECEIVER_NOT_EXPORTED` ignored below API 33; sender is implicit+setPackage, `minSdk 26`) *and* the three-sources-of-truth state problem with one change. |
| 2026-11-27 | Default ASR target: Parakeet Ultra int8 (not edda-v0.2) for the multilingual profile; ekko-v1-tiny for compact; Whisper tiny/base demoted. | Parakeet Ultra is a drop-in (no new runtime), keeps 25-language coverage incl. Danish, native punctuation. edda-v0.2 (8.58 WER) is the Danish-first bet but needs whisper.cpp — evaluate in P2.3 before committing. Whisper tiny/base = 96–133 WER on Danish, unusable. |
| 2026-11-27 | Keep SmolLM2-360M Q4_K_M as correction model for now. | Parakeet Ultra's native punctuation makes the LLM pass mostly redundant for it; Qwen3-0.6B thinking-mode budget awkward; Gemma 3 270M license gated. Re-scope Fix to lowercase models (P2.4) + make Fix non-destructive (P3.3). |
| 2026-11-27 | `stopService()` → `startService(ActionStop)` rather than patching around the dead graceful-stop path. | The graceful-stop machinery (`RecordingSessionLifecycle`) was designed for exactly this and is currently unreachable; fixing delivery is smaller and safer than new teardown code. |

## 5. Open questions for the owner

1. **P2.3 / P3.6 scope:** Invest in a whisper.cpp runtime for a Danish-first profile (edda-v0.2), and/or the IME fallback mode? Both are multi-week bets (P3.6 is also the Play Store hedge).
2. **P4.1 history:** Rewrite git history to drop the 57 MB AAR, or only stop tracking it going forward?
3. **Defaults:** Live insertion flipped ON by default — **answered 2026-11-28** (owner decision, `30ff321`). Remaining: OK to change the **default model** (P2.1) once device benchmarks pass — are current behavior-preserving release notes needed, or is pre-release breakage fine?
4. **Danish UI:** ~~Should the app ship a Danish `strings.xml` from the start of P4.6, or English-only for now?~~ — **answered 2026-11-28**: English-only for now; Danish (and possibly other languages) after the P4.2/P4.3 refactors. The strings migration (`07bda78`) is already resource-based, so translations become a drop-in `values-da/strings.xml`.

## 6. Gotchas (verified — do not rediscover these)

- Kotlin gotcha that bit three components in one commit: **`"\n".isNotBlank()` is `false`** — newline counts as whitespace, so `trim()`/`isNotBlank()` silently eat standalone line breaks. Wherever a newline is meaningful (segmenter commit filter, `cleanLiveTranscript`, `TextInsertionDraft` empty check), use explicit `contains('\n')`/`trim(' ', '\t')` style logic, never blanket `trim()`/`isNotBlank()`. Also: `String.trimStart()` with no args strips leading `\n`, which hid a commit boundary.
- ~~`stopService()` **never** delivers `onStartCommand` intents~~ — **fixed in `3bbd864`** (stop path now uses `startService(ActionStop)`). Background: never "stop" a service-with-worker via `stopService()` if the worker must finish work first.
- ~~`ContextCompat.RECEIVER_NOT_EXPORTED` is ignored below API 33~~ — **fixed in `890086b`** (transcripts now travel over the in-process `DictationSessionBus`; no broadcasts remain). Background: never reintroduce implicit broadcasts for transcripts without a signature permission.
- `LlamaAndroidBridge` loads its native lib in `init` (`System.loadLibrary`) — constructing it crashes hard on devices/emulators without the arm64 lib; the `correctionPipeline` is `lazy` so this surfaces on first Fix press and takes down the a11y service process. Wrap with `runCatching` + graceful "correction unavailable" fallback when touching this area.
- The streaming final decode is deliberately skipped (see the comment at the end of the streaming loop in `QuietTypeRecordingService.kt`) due to a native abort during teardown — do not "just re-enable" it; root-cause first (P1.6).
- `minBufferSize` is coerced to ≥ `SampleRateHz/5` (3200 bytes ≈ 100–200 ms) — any blocking work on the read thread drops audio silently.
- Whole-field `ACTION_SET_TEXT` triggers `TYPE_VIEW_CONTENT_CHANGED` back into `onAccessibilityEvent`, which currently does a full SharedPreferences load per event — measure after P1.5 to confirm the loop is gone.
- No build-time measurement exists anywhere; treat all existing perf constants as guesses. (Debug-build session metrics exist as of `ed07030`, but no on-device numbers have been recorded yet — `docs/BENCHMARKS.md` does not exist.)
- `keystore.properties` / keystores are correctly git-ignored; signing is optional for `assembleRelease` (builds unsigned).
- `sdkmanager` v12 uses minor-version platform names (`platforms;android-37.0`, not `platforms;android-37`) — the project's `compileSdk = 37` maps to `platforms;android-37.0`.
- Gradle/AGP will fail with "No space left on device" when the WSL disk fills; the host has chronic disk pressure (see Environment notes).

## 7. Plan changelog

- **2026-11-28 (evening, cont. 11)** — P4.7 done (`63efe78` + `186667d`): `offlineOnly` → `localDictationOnly` rename per owner decision (rename, don't gate — dictation is always local), onboarding/Settings copy fixes, THIRD_PARTY_NOTICES completed (Whisper tiny/base, SmolLM2, vendored llama.cpp), vendored llama.cpp pinned to upstream `d1b34251` (VERSION.txt with provenance note; found by binary-searching upstream history — sampled files byte-identical, bounded by the next vendored-path change `8c146a83` 2026-06-29), THREAT_MODEL.md rewritten for the real a11y surface (metadata-only event path, no throttling today — honest note, text read only on insertion/Fix), removed-broadcast-spoofing section, Fix→local-LLM flow, supply-chain section; stale "broadcast" wording fixed in PRIVACY.md/README.md. Full gate green (on the code commit).

- **2026-11-28 (evening, cont. 10)** — P4.6 done (`07bda78` on top of `1455888`+`39203d2`): all user-visible strings migrated to `strings.xml` (English-only baseline, §5 Q4 answered — Danish after the refactor). Scope included service-built strings (toasts, notifications, failure reasons, channels), onboarding copy as `@StringRes` ids in pure-JVM code, and readable block-reason phrases replacing raw enum names (two mappings: `TextInsertionBlockReason` vs `TextCorrectionBlockReason`). Data-layer strings (model catalog names/descriptions, download-policy/installer diagnostics, progress/enum display labels, clipboard labels) deliberately left English — queued for a post-refactor i18n sweep (listed in the P4.6 item). Tests updated to assert res ids (`OnboardingFlowTest`, `QuietTypeAccessibilityPresentationTest`); dead `yesNo()` deleted. Only remaining P4.6 sub-item is the instrumented smoke test, deferred (no device/emulator path on host or CI). Full gate green.

- **2026-11-28 (evening, cont. 9)** — P4.6 mostly done (`1455888` + `39203d2`): dead code deleted (236 net lines: status screen, AppConfig, download-plan trio, two dead dictation members, with their tests), 7 Robolectric round-trips added for `AppSettingsStore`/`DictationHistoryStore` (Robolectric 4.15.1), version string unified on `BuildConfig.VERSION_NAME`. Session-event contract confirmed already covered by `DictationSessionTest`. Remaining in P4.6: strings.xml migration (blocked on §5 Q4 owner decision) and the instrumented smoke test (no device/emulator path here or in CI). Full gate green; CI green on push.

- **2026-11-28 (evening, cont. 8)** — P4.5 validated end-to-end: all 28 commits pushed to origin (owner-approved; 57 MB AAR now in pushed history, §5 Q2 still open). First CI run passed first try (~6m17s: SDK/NDK provisioning, sherpa AAR checksum download, native llama build, full gate) with the sideload-ready debug APK artifact. §8 device checklist can start from a CI-built APK.

- **2026-11-28 (evening, cont. 7)** — P4.5 done (`8367934`): CI workflow (push/PR → full gate on ubuntu-latest, JDK 17 + setup-android + license acceptance + Gradle caching, debug APK artifact). AAR checksum enforced inside the build via `downloadSherpaAar` — no separate step. Local pre-flight green (ANDROID_HOME-only SDK resolution, `sdkmanager --licenses`). First CI run pending: 26 commits unpushed; pushing is an owner decision (public repo, history-rewrite question §5 Q2).

- **2026-11-28 (evening, cont. 6)** — P4.1 done (`dce37ea`): 57 MB sherpa AAR untracked, replaced by the SHA-256-verifying `downloadSherpaAar` Gradle task (checksum matches upstream release digest; end-to-end download tested on this host; checksum recorded in THIRD_PARTY_NOTICES.md). P4.4 done (`a5444a1`): `abiFilters arm64-v8a` (APKs now arm64-only), proguard keep rules for both JNI surfaces, release build verified green with all classes mapping to themselves. History rewrite remains owner decision (§5 Q2); fresh clones now need GitHub access on first build. Full gate + assembleRelease green.
- **2026-11-28 (evening, cont. 5)** — P2.0 done (`3eb0f5c`): benchmark harness for the owner device session — `docs/BENCHMARKS.md` procedure + results template, `SessionMetricsHistory` debug ring (4 tests) with a debug Settings card (Refresh/Copy/Clear, no adb needed), and `pss=` RAM sampling in session summaries (debug builds only). Measurements themselves remain owner-executed (§8 item 6). Full gate green.

- **2026-11-28 (evening, cont. 4)** — Device constraint recorded (owner-confirmed): no Android device can be attached to the dev host (corporate restrictions). P1.6 → `blocked` (owner-executed on a separate device). New §8 consolidates all scattered "verify on device" notes (P1.2–P1.5, P1.6 prep, P2.x benchmarks) into one owner-executed checklist. P4.6 deletion list corrected: `clean*` functions no longer duplicates (since `30ff321`), `OfflineLiveTranscriptCoordinator` already deleted (`0011a25`).

- **2026-11-28 (evening, cont. 3)** — P1.4 done (`30ff321`): newline + formatting support for live inserts (segmenter newline commit boundaries, trailing-newline survival through contract/coalescer/`TextInsertionDraft`, all-caps sentence capitalization; 11 new/updated JVM tests across 4 suites) and `liveSentenceInsertionEnabled` default flipped to `true` per owner decision. §5 Q3 half-answered. New gotcha: `"\n".isNotBlank()` is false. Full gate green.
- **2026-11-28 (evening, cont. 2)** — P1.5 mostly done (`a0deef2`): 400ms `LiveInsertCoalescer` (5 tests) with flush-before-terminal ordering; success toast final-insert only; process-wide settings cache in `AppSettingsStore`. (d) delta insertion found infeasible via a11y API (no insert action) — documented, whole-field rewrite retained. Full gate green.
- **2026-11-28 (evening, cont.)** — P1.4 mostly done (`0011a25`): region-based incremental live decode + tail-only final decode; `IncrementalLiveTranscriptTracker` (6 tests); `OfflineLiveTranscriptCoordinator` deleted as dead code; new `SessionEnded` bus event for fully-live sessions. Live-insertion default flip deferred to owner (§5) pending device validation. Full gate green.
- **2026-11-28 (evening)** — P1.3 done (`57183b9`): reader/decode thread split via `BoundedAudioQueue`; early-capture reader runs the whole session at urgent-audio priority; loops are pure consumers; drop counter surfaced as `dropped=` in metrics. `BoundedChunkBuffer` replaced by `BoundedAudioQueue` (7 tests). Full gate green. Wakelock deliberately deferred (noted on P1.3).
- **2026-11-28 (later still)** — P1.2 done (`00f48ef`): `RecognizerResidency` single-slot process-scoped recognizer cache with idle/pressure/mismatch eviction (7 JVM tests); recognizers retained on clean sessions only; MainActivity evicts on model delete/reinstall. Full gate green. Open device-validation items recorded on P1.2.
- **2026-11-28 (later)** — P1.1 done (`8c2e221`): mic opens before model load via `EarlyMicrophoneCapture` + `BoundedChunkBuffer` (10 s drop-oldest, 4 JVM tests); both loops take over the live recorder and replay buffered audio. Full gate green (`testDebugUnitTest lintDebug assembleDebug`).
- **2026-11-28** — Phase 0 complete. P0.1 `3bbd864`, P0.2 `890086b`, P0.3 `4b24ff1`, P0.5 `3f226ac`, P0.4 `ed07030`. Verified by `./gradlew testDebugUnitTest assembleDebug` (green, incl. native llama build). New gotchas recorded: sdkmanager platform naming, chronic host disk pressure. Found+fixed during P0.3: blank-final-transcript stuck-Processing state. Environment: local.properties created, SDK platform 37.0 + build-tools 36.0.0 + NDK 28.2.13676358 installed.
- **2026-11-27** — Initial plan created from `docs/REVIEW-2026-11-27.md`. All items `todo`; baseline `ee8a09e`.

## 8. Device validation checklist (owner-executed — no device can be attached to the dev host)

The dev host cannot attach an Android device (corporate restrictions, §1). Everything below must be run by the owner on a real arm64 device with a debug build installed; the debug metrics summary (`SessionMetrics`, `ed07030`) is the primary instrument — it logs durations/counts only, never transcript content. Copy this list, run through it, and report results back so statuses can move from "still to verify" to `done`.

1. **Recognizer residency (P1.2, `00f48ef`)** — After a clean dictation: second session's summary shows `load=n/a` (cache hit). Actual RAM held by the resident recognizer (~0.5 GB expected for Parakeet-class int8) via Android Studio memory profiler or `dumpsys meminfo`. After 5 idle minutes, the recognizer is released — verify native `release()` from the main thread (idle eviction) does not abort (it previously only ever ran on the worker thread). Also verify eviction fires at `TRIM_MEMORY_RUNNING_CRITICAL`/`onLowMemory`, and after deleting/reinstalling a model in MainActivity.
2. **Audio continuity (P1.3, `57183b9`)** — 60 s live dictation on a mid-range device: `dropped=` stays `n/a` the whole time (any number means the reader/decode split is dropping audio under load).
3. **Live-insert formatting (P1.4, `30ff321`)** — Dictate with short pauses into a real field (e.g. a notes app): each pause produces a real line break (no lost words, no stray space before the newline), and all-caps ASR output comes out sentence-capitalized (first word, after `.`, after each line break). Text appears while speaking (default is now ON).
4. **Insertion-path jank (P1.5, `a0deef2`)** — Live dictation into a long multi-hundred-line field: no visible flicker/jank in the target app from the 400 ms whole-field rewrites, and no toast storm (success toast only fires on the final insert).
5. **P1.6 prep (item blocked here)** — Reproduce the streaming-teardown native abort (start a streaming session, stop quickly, repeat); note the exact sequence. With a debug build, raise offline decode threads 2→4 (`SherpaRuntimeConfig`) and compare `liveRtf`/`finalRtf` in the summary across 10/30/60 s dictations; watch thermals.
6. **Release-build smoke (P4.4)** — Sideload `app-release-unsigned.apk` (42 MB, R8-minified) and run one full dictation per runtime (offline + streaming): the keep rules preserve JNI class names, but only a real run proves the native lookups succeed.
7. **Benchmarks (P2.0, `3eb0f5c`)** — Follow `docs/BENCHMARKS.md` (harness is built): per model, cold-load session after force-stop, then 10/30/60 s runs recording `firstText`/`liveRtf`/`finalRtf`/`dropped`/`pss` from the Settings → Session metrics card (Copy button; no adb needed). Paste raw lines and fill the results table in `docs/BENCHMARKS.md`. All Phase 2 model decisions cite those numbers.
