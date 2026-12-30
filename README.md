# Chess Diary

Native Kotlin + Jetpack Compose Android app for reviewing chess games on-device with Stockfish 19.

## Download

Grab the latest APK from the **[Releases page](https://github.com/satted56/chess-diary/releases/latest)** and open it on your phone.

- Requires an **arm64** Android device running **Android 8.0 (API 26)** or newer.
- On first install, allow "Install unknown apps" for your browser or file manager when prompted.

## What it does

- Fetch recent chess.com games by username.
- Paste a PGN and choose whether to review from White's or Black's perspective.
- Play moves on an interactive board, then analyse that game.
- Game Summary screen after analysis (and when opening a saved game):
  - player names, ratings, result and Lichess-formula accuracy per player,
  - move-count table: `Book` / `Brilliant` / `Best` / `Excellent` / `Good` / `Inaccuracy` / `Mistake` / `Miss` / `Blunder` / `Critical`,
  - opening name and a simple evaluation graph,
  - phase breakdown (Opening / Middlegame / Endgame) with accuracy, mistakes and blunders per player,
  - fixed-bottom Start Review button opening the review at move 1.
- Review saved games in a coach-style layout:
  - pinned fixed-height coach speech bubble with scrollable text, varied explanations and eval chip,
  - full-width board with a thin eval bar and last-move highlight,
  - horizontal tappable move strip with prev/next arrows,
  - Summary, Explain (longer reasoning + engine line), Best (best-move arrow) and Next controls,
  - coach labels: `Book` / `Brilliant` / `Best` / `Excellent` / `Good` / `Inaccuracy` / `Mistake` / `Blunder`,
  - bundled CC0 opening book from `lichess-org/chess-openings` for Book labels and opening names.
  - phases use book moves for the opening and start the endgame once six or fewer queens/rooks/bishops/knights remain.
- Analysis runs on-device in a bundled arm64 Stockfish process and can be cancelled.
- Board Stockfish levels use `UCI_LimitStrength` + `UCI_Elo` with a 1-second movetime at 1320+ Elo; below 1320 it searches MultiPV 8 and picks by softmax on centipawn loss. Temperatures live in `BOARD_SOFTMAX_TEMPERATURES` in `app/src/main/java/com/chessdiary/app/engine/EngineStrength.kt`. Analysis always runs at full strength, and mate in 1 is always played.
- Analysed games are stored locally in Room.
- Classic black-and-white board with a white coordinate frame; moves played on the interactive board give a slight vibration and move-specific sound effects.
- Light and dark themes use a minimal white / near-black design with Inter, pill buttons and thin borders.

## Engine packaging

The Stockfish 19 arm64 executable is bundled at:

```
app/src/main/jniLibs/arm64-v8a/libstockfish.so
```

`useLegacyPackaging = true` extracts it into `nativeLibraryDir`, and `UciEngine` launches it as a child process and talks UCI over stdin/stdout. No JNI, localhost server, or Termux runtime is needed.

Only arm64 Android devices are supported by this APK. The engine binary is about 97 MB; the debug APK is correspondingly large.

## Build locally

Requirements: JDK 17, Android SDK platform 34, build-tools 34.0.0, and an arm64 host to run the real-engine integration tests.

```bash
./gradlew testDebugUnitTest assembleDebug
```

The debug APK is written to:

```
app/build/outputs/apk/debug/app-debug.apk
```

On Termux, `aapt2` may need to be overridden on the command line:

```bash
./gradlew testDebugUnitTest assembleDebug \
  -Pandroid.aapt2FromMavenOverride=/data/data/com.termux/files/usr/bin/aapt2
```

## GitHub Actions

`.github/workflows/android-debug.yml` runs the unit tests, builds the debug APK, checks that `lib/arm64-v8a/libstockfish.so` is packaged, and uploads the APK as the `chess-diary-debug-apk` artifact.

The real-engine tests are skipped automatically on non-arm64 runners; the rest of the unit tests run on the standard x86_64 GitHub runner.

## Releases

Build artifacts are never committed to Git (see `.gitignore`). To publish an installable APK, push a version tag:

```bash
git tag v1.0.0
git push origin v1.0.0
```

The workflow then builds the debug APK and attaches it as `chess-diary-v1.0.0-debug.apk` to a GitHub Release. APKs are also available from each workflow run's artifacts for 14 days.

## Install

Easiest: download the APK from the Releases page and open it on the device.

Or install the locally built APK over adb:

```bash
adb install -r app/build/outputs/apk/debug/app-debug.apk
```

Or copy the APK to an arm64 Android device and open it to sideload it.
