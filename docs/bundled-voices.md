# Bundled voices

Since v1.8.1 Prosona is published in three forms from one code base:

| Artifact | Voices inside | Built by |
|---|---|---|
| `Prosona-<tag>-arm64-v8a.apk` (and F-Droid) | none | `:app:assembleRelease` |
| `Prosona-<tag>-with-voice.apk` | the three below, as assets | `:app:assembleWithVoice` |
| `Prosona-<tag>.aab` (Google Play) | the three below, in the install-time asset pack `:voicepack` | `:app:bundleRelease` |

All three have the same `applicationId`, permissions, code and fonts, and the two APKs the same signing key, so each
installs over the other. No Play library is involved: an install-time pack is one more split, read with `AssetManager`.

## The voices

| Pack | Voice | License | Files on the phone |
|---|---|---|---|
| `sherpa-onnx-supertonic-3-tts-int8-2026-05-11` | main voice, 22 languages, 10 speakers | BigScience Open RAIL-M | 145.3 MB |
| `vits-piper-en_GB-cori-medium` | British English, female | public domain, trained from scratch on LibriVox | 63.5 MB |
| `vits-piper-en_US-norman-medium` | American English, male | public domain, trained from scratch on LibriVox | 63.5 MB |
| `espeak-data` | espeak-ng data, one copy for both Piper voices | GPL-3.0-or-later | 18.0 MB |

**Choosing another Piper voice?** Read the "Training" line of its `MODEL_CARD`, not only "License". Most English Piper
voices (alba, alan, amy, joe, ryan, libritts_r, vctk …) are fine-tuned from `lessac`, whose recordings come under a
research licence. Voices that are non-commercial, or built on one that is, do not ship.

## Building

```bash
python3 scripts/bundled_voices.py fetch
```

Only `assembleWithVoice` and `bundleRelease` need this (so `./gradlew assemble` does too). It downloads the three archives into `voicepack/.cache/`, checks their SHA-256 and stages the files in
`voicepack/src/main/assets/voices/`. Both folders are ignored by git; `scripts/qa-gate.sh` fails if a model is ever
tracked. Gradle runs `verify` against `voicepack/SHA256SUMS` before it packages voices, so a missing, truncated, altered
or extra file stops the build. The lightweight APK needs none of this. To look inside a finished file:

```bash
python3 scripts/bundled_voices.py check app/build/outputs/apk/release/app-release-unsigned.apk --voices none
```

```bash
python3 scripts/bundled_voices.py check app/build/outputs/apk/withVoice/app-withVoice-unsigned.apk --voices bundled
```

## Where the archives come from

Supertone's project is archived, so the sherpa-onnx release may not be there for ever. `fetch` takes the first source
that has the right bytes; the pinned SHA-256 decides, so a mirror needs no trust:

1. the repository variable `PROSONA_VOICE_MIRROR` (a base URL), when set;
2. the [sherpa-onnx `tts-models` release](https://github.com/k2-fsa/sherpa-onnx/releases/tag/tts-models);
3. our own copy, the release `bundled-voices-1` of this repository.

**The third has to be created once by the maintainer**: a GitHub release with the tag `bundled-voices-1`, marked as a
pre-release so that "latest release" stays the app, holding the three `.tar.bz2` files from `voicepack/.cache/`. The tag
must not start with `v`, because `release.yml` runs on `v*` tags. No secret is needed. Keep an offline copy as well.

## In the app

- `BundledVoices` lists a voice only when every file it needs is in the app. Nothing is written to Room, so when a
  lightweight APK replaces a bundled build the voices are simply gone, and a setting that names one falls back to an
  imported voice or to "No voices yet".
- It looks again before every load: for a missing asset sherpa-onnx ends the process, which no `catch` can stop.
- `.onnx` files are stored uncompressed. sherpa-onnx copies each model into memory while it creates the session, then
  frees the copy; a compressed asset would need a second buffer. The memory guard counts the assets' real size.
- The ids are those of the upstream packs. Importing the same pack by hand is refused while it is built in, and a copy
  imported earlier takes the bundled one's place. Imported voices stay the default over bundled ones.
