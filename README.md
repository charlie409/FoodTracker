# FoodTracker

FoodTracker is a native Android food logger written in Kotlin and Jetpack Compose. It records what you eat and writes the nutrition to Android Health Connect so another app can read it. It does not include charts, history dashboards, or analytics screens. After you confirm a meal, the app shows that the items were logged.

Package name: `com.charlie409.foodtracker`  
Minimum Android: 9 (API 28)  
Target Android: 16 (API 36)

## Get the APK

Download the current debug APK from GitHub Releases:

**[FoodTracker-debug.apk](https://github.com/charlie409/FoodTracker/releases/download/v1.0.3/FoodTracker-debug.apk)**

Release page: [https://github.com/charlie409/FoodTracker/releases/tag/v1.0.3](https://github.com/charlie409/FoodTracker/releases/tag/v1.0.3)

The APK is not committed to the repository. It is about 149 MB, which is over GitHub’s 100 MB file limit for normal git files, so it is published as a release asset instead.

Copy `FoodTracker-debug.apk` to a phone, or install it with:

```bash
adb install -r FoodTracker-debug.apk
```

This debug APK is signed with the Android debug certificate. On the phone, allow installs from the source you used to copy the file (Files, Drive, USB, and so on).

You can also build the APK yourself (see [Build from source](#build-from-source)). After a successful build, Gradle writes:

```text
app/build/outputs/apk/debug/app-debug.apk
```

## First launch

1. Install the APK and open FoodTracker.
2. Health Connect must be available:
   - Android 14 and later: Health Connect is part of the system.
   - Android 9 to 13: install Health Connect from the Play Store.
3. When you log a meal, grant Health Connect permission to write nutrition and hydration. You can also grant this from Settings in the app.
4. Camera permission is needed for photo and barcode logging. Microphone permission is needed for voice logging.

The other app that reads your data should request Health Connect read access for nutrition, and hydration if it wants drink volumes.

## How logging works

The home screen has four ways to log:

| Action | What it does | Needs a network? | Needs an AI key? |
| --- | --- | --- | --- |
| Photo | Identifies foods from a meal photo and estimates grams | Only for cloud models | No, if you use on-device Gemini or free labels |
| Barcode | Looks up a packaged product | Yes, Open Food Facts | No |
| Voice | Speech-to-text, then matches foods | Speech can be on-device; branded search needs network | No |
| Search | Finds UK generic foods and branded products | Branded search needs network; CoFID search is offline | No |

Every path ends on a confirm screen. You can change grams and meal type (breakfast, lunch, dinner, snack), then tap **Log to Health Connect**. Nothing is written until you confirm.

Recently logged foods appear on the home screen so you can log them again. That list is only for re-logging, not a history dashboard.

If a barcode is missing, type the digits on the barcode screen, or use search.

## Photo and AI options

Open **Settings** to choose a provider and paste keys. Keys stay on the device.

**Free, no API key**

- **On-device Gemini**: Gemini Nano through ML Kit, on phones that support Android AICore. The model may download the first time. Some phones will report that Nano is unavailable.
- **Free labels**: bundled ML Kit image labels. Works on more phones, but the names are coarse, so check the confirm screen.

**Cloud, needs a key**

- Gemini: `GEMINI_API_KEY`
- OpenAI: `OPENAI_API_KEY`
- xAI: `XAI_API_KEY`
- OpenRouter: `OPENROUTER_API_KEY`, optional `OPENROUTER_MODEL` (default `google/gemini-2.5-flash`)

You can set keys in three places:

1. The in-app Settings screen
2. Environment variables when building
3. A gitignored `secrets.properties` file in the repo root

**Auto** uses a cloud key if one is saved. If no key is saved, it tries on-device Gemini, then free labels.

Voice logging uses the phone speech recogniser and a local meal parser. If a cloud key or on-device Gemini is available, that is used to parse the spoken meal first.

## Quick actions and haptics

- Long-press the app icon for shortcuts: Photo, Barcode, Voice, Search.
- Add the **Log food** Quick Settings tile to open photo logging.
- Key actions such as capture, barcode match, and confirm use haptic feedback.

## Food data

Generic UK foods are bundled from McCance and Widdowson’s *Composition of Foods Integrated Dataset* (CoFID) 2021, including the published old-foods file. That is 3,279 foods. Search for foods such as banana, porridge, or baked beans works offline.

Packaged and branded foods, including barcodes, come from Open Food Facts at lookup time.

Attribution:

- CoFID: Contains public sector information licensed under the [Open Government Licence v3.0](https://www.nationalarchives.gov.uk/doc/open-government-licence/version/3/). Source: [Composition of foods integrated dataset (CoFID)](https://www.gov.uk/government/publications/composition-of-foods-integrated-dataset-cofid).
- Open Food Facts: data under the [Open Database License](https://opendatacommons.org/licenses/odbl/1-0/). See [https://openfoodfacts.org](https://openfoodfacts.org). The app sends the User-Agent `FoodTracker/1.0 (https://github.com/charlie409/FoodTracker)`.

The app does not ship a made-up food list.

## Health Connect records

For each confirmed food, FoodTracker writes a `NutritionRecord` with the food name, meal type, and every nutrient the source provides, including:

- Energy (kcal)
- Protein, total fat, carbohydrate, sugars, fibre
- Saturated, monounsaturated, polyunsaturated, and trans fat
- Cholesterol
- Sodium, potassium, calcium, magnesium, phosphorus, iron, copper, zinc, chloride, manganese, selenium, iodine
- Vitamins A, C, D, E, K, B6, B12, thiamin, riboflavin, niacin, folate, pantothenic acid, biotin
- Caffeine, when present

If the item is treated as a drink, it also writes a `HydrationRecord` using the logged grams as millilitres.

Declared Health Connect permissions:

- `android.permission.health.WRITE_NUTRITION`
- `android.permission.health.WRITE_HYDRATION`

## Build from source

Requirements:

- JDK 17 or newer
- Android SDK with `compileSdk 36`, platform tools, and build-tools 36

```bash
./gradlew testDebugUnitTest lintDebug assembleDebug
```

Then copy the APK:

```bash
mkdir -p dist
cp app/build/outputs/apk/debug/app-debug.apk dist/FoodTracker-debug.apk
```

To publish a new download on GitHub, attach that APK to a release. Do not commit the APK; it is too large for a normal git push.

Optional cloud keys at build time:

```bash
export GEMINI_API_KEY=...
export OPENAI_API_KEY=...
export XAI_API_KEY=...
export OPENROUTER_API_KEY=...
export OPENROUTER_MODEL=google/gemini-2.5-flash
./gradlew assembleDebug
```

Or create `secrets.properties` (do not commit it):

```properties
GEMINI_API_KEY=
OPENAI_API_KEY=
XAI_API_KEY=
OPENROUTER_API_KEY=
OPENROUTER_MODEL=google/gemini-2.5-flash
```

`local.properties` should contain your SDK path, for example `sdk.dir=/opt/android-sdk`. It is gitignored.

## Project layout

```text
app/src/main/java/com/charlie409/foodtracker/
  MainActivity.kt              UI: home, search, barcode, photo, voice, confirm, settings
  data/                        CoFID, Open Food Facts, meal parsing, recents
  health/HealthConnectWriter.kt
  ai/                          Cloud providers and on-device Gemini / labels
app/src/main/assets/cofid.json.gz
```

## What this app does not do

- No calorie charts, streaks, or nutrient dashboards
- No account or cloud sync of its own
- No Play Store release signing; the current APK is a debug build
