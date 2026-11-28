# On-device benchmarks (P2.0)

All Phase 2 model decisions (default model, runtime upgrades, correction-model
scope) cite the numbers recorded here — never desktop WER tables. The dev host
cannot attach an Android device (corporate restrictions), so these
measurements are **owner-executed on a real arm64 device** with a debug build;
everything needed is visible in the app itself, no adb required.

## Prerequisites

- Debug build installed on an arm64 device (`./gradlew assembleDebug` on the
  dev host, then install the APK on the device).
- The model(s) under test downloaded via the Models screen.
- Settings → **Session metrics (debug)** card visible (debug builds only) —
  it lists recent session summaries with a **Copy** button.

## Reading a summary line

Each dictation session ends with one line like:

```
session #12 model=parakeet-rt-v3-0.7b load=1240ms mic=38.0ms audio=30200ms liveDecodes=14 lastLive=890ms liveRtf=0.31 firstText=2210ms final=640ms finalRtf=0.02 dropped=n/a pss=412MB total=31500ms
```

| Field | Meaning |
|---|---|
| `load` | Recognizer construction time. `n/a` = cache hit (resident from a previous clean session) — this is P1.2 residency working. |
| `mic` | Mic-open time (should be tens of ms). |
| `audio` | Captured audio duration (ms). |
| `liveDecodes` | Number of incremental live decodes this session. |
| `lastLive` | Duration of the last live decode window. |
| `liveRtf` | RTF of that last live window (`lastLive` / its audio length). The steady-state speed indicator — **must stay well under 1.0**. |
| `firstText` | Time from session start to the first inserted text — the perceived "it heard me" latency. |
| `final` | Final (tail-region) decode duration after stop. |
| `finalRtf` | Final decode RTF over the captured audio. |
| `dropped` | Audio dropped by the bounded queue. **Must be `n/a`** — any number means the device can't keep up. |
| `pss` | Process PSS sampled at session end (includes the resident recognizer). The per-model RAM cost. |
| `total` | Wall-clock session length. |

Privacy: summaries contain durations, counts, and model names only — never
transcript or audio content — so copying them off the device is safe.

## Procedure (per model × duration)

1. **Cold load:** force-stop the app (system Settings → Apps → QuietType →
   Force stop), relaunch, run one short dictation. Record `load=` from that
   session. Every session after it should show `load=n/a` (residency).
2. **Runs:** for each duration **10 s / 30 s / 60 s** (60 s hits the designed
   capture cap), dictate continuously — reading any text aloud is fine, the
   content is never recorded. Stop, wait for the final insert, then hit
   **Refresh** in the Session metrics card.
3. **Record** from that line: `firstText`, `liveRtf`, `finalRtf`, `dropped`,
   `pss`. Two runs per cell; note the worse value.
4. **RAM cross-check (once per model):** Developer options → Running services
   while the model is resident, compare against `pss`.
5. Repeat for each model under test (switch via the Models screen — a switch
   also evicts the previous resident recognizer, so step 1's cold-load note
   applies per model).

## Results

_Replace this section with one table per device; keep the device model,
Android version, and build date in the heading._

### Device: _<model, Android version>_

| Model | Cold load | firstText 10 s / 30 s / 60 s | liveRtf 10 s / 30 s / 60 s | finalRtf 10 s / 30 s / 60 s | dropped | pss |
|---|---|---|---|---|---|---|
| _e.g. parakeet-rt-v3-0.7b_ | _ms_ | _ms / ms / ms_ | _x.xx / x.xx / x.xx_ | _x.xx / x.xx / x.xx_ | _n/a_ | _MB_ |

Paste the raw summary lines under each table (Copy button) for provenance.
