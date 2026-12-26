# FoodTracker

Native Android food logger. It records meals and writes nutrition to Health Connect so another app can read the data. There are no charts or history dashboards.

## Install

A debug APK is produced at `dist/FoodTracker-debug.apk` after:

```bash
./gradlew assembleDebug
```

Install with `adb install -r dist/FoodTracker-debug.apk`, or copy the APK to a phone and allow installs from that source.

Health Connect must be available (built in on Android 14+, or installed from Play on Android 9–13). Grant nutrition and hydration write access when asked.

## Logging

- Photo of a meal: identifies foods and estimates grams. Works without a key via on-device Gemini Nano on supported phones, with free ML Kit image labels as a fallback. Cloud models need one of `GEMINI_API_KEY`, `OPENAI_API_KEY`, `XAI_API_KEY`, or `OPENROUTER_API_KEY` (build env, `secrets.properties`, or Settings). OpenRouter uses `OPENROUTER_MODEL` when set, otherwise `google/gemini-2.5-flash`.
- Barcode: Open Food Facts.
- Voice: on-device speech recognition, then UK food matching. A vision/LLM key improves parsing when present.
- Text search: McCance and Widdowson CoFID for generic UK foods, plus Open Food Facts for branded products.

Quick actions: launcher shortcuts for photo, barcode, voice, and search, plus a Quick Settings tile that opens photo logging. Key actions use haptics.

## Data sources

- CoFID 2021 and the published old-foods file, Open Government Licence v3.0.
- Open Food Facts, Open Database License. Requests send a FoodTracker User-Agent.

## Health Connect

Each confirmed food writes a `NutritionRecord` (energy, macros, and micronutrients when the source provides them). Drinks also write a `HydrationRecord`.

## Build

Requires JDK 17+ and the Android SDK (`compileSdk 36`).

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```
