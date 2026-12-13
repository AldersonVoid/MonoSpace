# MonoSpace

Ultra-lightweight (**~572 KB** release APK), fast, and minimal Android in-app virtual cloner designed for low-end CPUs and weak GPUs.

**Author:** [AldersonVoid](https://github.com/AldersonVoid)

---

## Features

- **Zero Separate APK Installs:** Clones run directly inside MonoSpace's isolated virtual container powered by an optimized `Bcore` (Dobby + xDL) virtualization engine — no APK repackaging or system install prompts.
- **Unified Clone Grid (`#1`, `#2`, `#3`...):** All cloned apps live in a single clean 3-column **My Clones** grid instead of nested Space tabs. Tap **+ Add App** to clone an app into the next free isolated slot automatically.
- **Ultra-Lightweight (~572 KB APK):**
  - Pure Android Framework UI (`android.app.Activity`, `GridView`, `ListView`, `ExecutorService`, `Handler`) — zero Material/AppCompat/Compose/RecyclerView bloat.
  - `Bcore` stripped of unused libraries, continuous background `logcat` spawning, telemetry uploaders, and artificial startup `Thread.sleep` delays.
  - R8-minified single-DEX release build targeting `arm64-v8a`.
- **Weak-GPU Friendly ("Obsidian Minimal" UI):**
  - Flat obsidian surfaces (`#0B0C0E` / `#14161A`) with `1dp` hairline borders and `0dp` elevation (no blur or shadow overdraw).
  - Downsampled `44dp` LRU bitmap icon cache decoded asynchronously on background threads.
- **Per-Clone Controls (Long-Press):**
  - **Open App**
  - **Clone Again (`#N+1`)**
  - **Force Stop (Free RAM)**
  - **Clear App Data**
  - **Remove Clone**

## Tech Stack

| Component | Details |
| :--- | :--- |
| **Language** | Kotlin + Java (Android Framework UI) |
| **Container Engine** | Optimized `Bcore` (Dobby + xDL native hooks, Android 14 compatible) |
| **ABI** | `arm64-v8a` |
| **Min / Target / Compile SDK** | `24` / `28` / `36` |
| **Release APK Size** | ~572 KB (R8 minified + resource shrunk) |

## Project Structure

```text
monospace/
├── app/                # MonoSpace UI, MonoSpaceApp, IconCache, MainActivity
├── Bcore/              # Virtualization container core & C++ native hooks
├── black-reflection/   # Reflection helper annotations
└── compiler/           # Annotation processor for black-reflection
```

## Build from Source

### Prerequisites
- JDK 21
- Android SDK (`compileSdk 36`, `build-tools 35.0.0`+)
- Android NDK (`29.0.13846066`)

### Build Release APK
```bash
./gradlew :app:assembleRelease
```
The signed release APK will be generated at:
`app/build/outputs/apk/release/app-release.apk`

## Download

Pre-built APK is available on the [Releases](https://github.com/AldersonVoid/MonoSpace/releases) page.

## Credits

- Built and optimized by **AldersonVoid**
- Virtualization core based on [NewBlackbox](https://github.com/ALEX5402/NewBlackbox) / BlackBox
