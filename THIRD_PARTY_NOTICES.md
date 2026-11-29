# QuietType Third-Party Notices

This file tracks third-party software and model artifacts used by QuietType. It must be reviewed before every public binary release.

## Android and Kotlin build/runtime dependencies

| Component | Use | License / notice status |
| --- | --- | --- |
| Android Gradle Plugin | Android build tooling | Android Open Source Project / Apache-2.0 ecosystem. Verify exact notices for the release toolchain. |
| Kotlin | App language and Compose compiler plugin | Apache-2.0. |
| AndroidX Activity Compose | Compose Activity integration | Apache-2.0. |
| AndroidX Core KTX | Android compatibility helpers | Apache-2.0. |
| AndroidX Lifecycle Runtime Compose | Lifecycle-aware Compose state | Apache-2.0. |
| Jetpack Compose UI / Material 3 | App UI and Material You components | Apache-2.0. |
| Apache Commons Compress | Tar/BZip2 model archive inspection/extraction | Apache-2.0. |
| JUnit | Local unit tests | Eclipse Public License 1.0. Test-only dependency. |
| AndroidX Test / Espresso | Instrumentation test dependencies | Apache-2.0. Test-only dependencies. |

## Native ASR runtime

| Component | Use | Source | License / notice status |
| --- | --- | --- | --- |
| sherpa-onnx 1.13.3 Android AAR | Local ASR runtime, downloaded at build time by the `downloadSherpaAar` Gradle task (untracked binary). Pinned URL: https://github.com/k2-fsa/sherpa-onnx/releases/download/v1.13.3/sherpa-onnx-1.13.3.aar | https://github.com/k2-fsa/sherpa-onnx | Apache-2.0 according to upstream project license. SHA-256 (verified against the upstream v1.13.3 release asset and enforced by the build): `243ad797a3b6e75ebbeaf7a2ab4aec0777e7d71b730685abb762a120940b07b6`. Before public release, verify the included native libraries and any bundled third-party notices from the upstream release artifact. |

## Bundled model artifacts

| Component | Use | Source | License / notice status |
| --- | --- | --- | --- |
| silero-vad int8 | Speech-activity detection for silence auto-stop, bundled in the APK at `app/src/main/assets/silero_vad.int8.onnx` (213 KB). | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/silero_vad.int8.onnx | MIT (https://github.com/snakers4/silero-vad, verified 2026-11-29). SHA-256 `c36d490aff5ab924ca6c7aeec4d8f6bd3d22db6fa17611b9c5b17eae58ac3a20` (matches the upstream release asset digest; on-host load verified against the pinned sherpa-onnx 1.13.3 runtime). |

## Vendored native inference runtime (llama.cpp / ggml)

| Component | Use | Source | License / notice status |
| --- | --- | --- | --- |
| llama.cpp / ggml | Local LLM inference for the Fix correction feature (SmolLM2 GGUF), compiled from source by the `llama-android` Gradle module. Vendored as a trimmed subset of the upstream tree (`cmake/`, `ggml/`, `include/`, `src/` runtime sources only). Upstream commit pinned in `third_party/llama.cpp/VERSION.txt`: `d1b34251bc57b696a5c91968069f8a0e6be13ef4` (2026-06-28, ggml 0.15.3). | https://github.com/ggml-org/llama.cpp | MIT (full text in `third_party/llama.cpp/LICENSE`, Copyright (c) 2023-2026 The ggml authors). Vendored files verified byte-identical to the pinned commit (see VERSION.txt for the verification note). |

## Downloadable ASR model artifacts

QuietType downloads model archives only after explicit user action. Each visible model must have URL, SHA-256, size, license/source, and runtime-required files documented before public release.

| Model ID | User-facing name | Source URL | SHA-256 | License / notice status |
| --- | --- | --- | --- | --- |
| `sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8` | Parakeet TDT v3 multilingual int8 | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v3-int8.tar.bz2 | `1495e91b59d7fc53ddca91f3431758ec99f8fa253fdb0e1e851be0f72b14b0f9` | CC-BY-4.0 model, Apache-2.0 runtime. Digest updated 2026-11-29 after the upstream 2026-11-07 re-upload of the asr-models assets; verify against the release API digest before every public release. |
| `sherpa-onnx-nemo-parakeet-tdt-0.6b-ultra-int8` | Parakeet TDT v3 Ultra multilingual int8 | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-ultra-int8.tar.bz2 | `d216b71d7f628b3f2f2a20ee7ead39ff0b075984959eb4bf6ddf8dc8da737c09` | CC-BY-4.0 model (moondream/parakeet-ultra), Apache-2.0 runtime. Digest from the release API, re-verified by hashing the downloaded asset 2026-11-29; on-host load verified against the pinned runtime. |
| `sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8` | Parakeet TDT v2 English int8 | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-parakeet-tdt-0.6b-v2-int8.tar.bz2 | `6fc4426b54aa549a0019b8a75b8dea59164e71790a37ac56a045ad57f915f714` | CC-BY-4.0 model, Apache-2.0 runtime. Digest updated 2026-11-29 after the upstream 2026-11-07 re-upload; verify against the release API digest before every public release. |
| `sherpa-onnx-nemo-fast-conformer-ctc-multilingual-int8` | Compact multilingual fallback | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-nemo-fast-conformer-ctc-be-de-en-es-fr-hr-it-pl-ru-uk-20k-int8.tar.bz2 | `2116eebbfc923ee3332a244e8c933ccc1b7e6783070f7bf842d0b5fc64f6ae33` | Catalog currently requires release NOTICE review. Do not publish until upstream model license and attribution are verified. |
| `sherpa-onnx-streaming-zipformer-en-int8` | Compact streaming English | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-streaming-zipformer-en-20M-2023-02-17.tar.bz2 | `9c559283e8498d3fe95913c79ca1cb454bb26281ac2b102b41306c7d752765d9` | Catalog currently requires release NOTICE review. Do not publish until upstream model license and attribution are verified. |
| `whisper-cpp-ggml-tiny` | Whisper tiny multilingual (legacy, Custom profile only) | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2 | `c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1` | Apache-2.0 runtime; OpenAI Whisper model terms require release NOTICE review before public release. |
| `whisper-cpp-ggml-base` | Whisper base multilingual (legacy, Custom profile only) | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.tar.bz2 | `911b2083efd7c0dca2ac3b358b75222660dc09fb716d64fbfc417ba6c99ff3de` | Apache-2.0 runtime; OpenAI Whisper model terms require release NOTICE review before public release. |
| `whisper-cpp-ggml-tiny` | Whisper tiny multilingual | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-tiny.tar.bz2 | `c46116994e539aa165266d96b325252728429c12535eb9d8b6a2b10f129e66b1` | Catalog: Apache-2.0 runtime; OpenAI Whisper model license/terms require release NOTICE review. Do not publish until the Whisper model license and attribution are verified. |
| `whisper-cpp-ggml-base` | Whisper base multilingual | https://github.com/k2-fsa/sherpa-onnx/releases/download/asr-models/sherpa-onnx-whisper-base.tar.bz2 | `911b2083efd7c0dca2ac3b358b75222660dc09fb716d64fbfc417ba6c99ff3de` | Catalog: Apache-2.0 runtime; OpenAI Whisper model license/terms require release NOTICE review. Do not publish until the Whisper model license and attribution are verified. |

## Downloadable correction model artifacts

| Model ID | User-facing name | Source URL | SHA-256 | License / notice status |
| --- | --- | --- | --- | --- |
| `smollm2-360m-instruct-q4-k-m` | SmolLM2 360M Instruct Q4_K_M | https://huggingface.co/bartowski/SmolLM2-360M-Instruct-GGUF/resolve/main/SmolLM2-360M-Instruct-Q4_K_M.gguf | `2fa3f013dcdd7b99f9b237717fa0b12d75bbb89984cc1274be1471a465bac9c2` | Catalog: Apache-2.0 model family; GGUF artifact from Hugging Face. Verify the upstream model card (HuggingFaceTB/SmolLM2-360M-Instruct) and the bartowski quantization repo licenses and attribution text before public release. |

## Release gate

Before publishing a binary to GitHub Releases, F-Droid, or Google Play:

1. Verify every license above against the exact dependency/model artifact version being shipped.
2. Add any required copyright/attribution text from model cards and native runtime artifacts.
3. Confirm no proprietary or non-redistributable model/runtime artifact is bundled or required by the release channel.
4. Publish source, license, checksum, and attribution information alongside the release.
