# Android 16 KB Page Size Compatibility Fix Report

**Project:** Smart Screenshot & Image Intelligence Application (`com.example.photo`)  
**Target:** Android 15+ (API 35 / 37) 16 KB Page Size ELF & Zip Alignment Compliance  
**Date:** November 23, 2026  
**Final Status:** **BUILD FIXED — RUNTIME VERIFICATION PENDING**

---

## 1. Original Problem

Google Play Console and Android SDK 16 KB compatibility audit tools reported:

```text
APK is not compatible with 16 KB devices.

Unaligned native library:
lib/arm64-v8a/libtensorflowlite_jni.so
```

When packaged on Android 15+ devices running kernels configured with 16 KB memory pages (`PAGE_SIZE = 16384`), shared libraries whose ELF `LOAD` segments are compiled with standard 4 KB alignment (`0x1000`) cannot be mapped into memory by the Android 64-bit dynamic linker (`linker64`). This causes an abort during `dlopen` (`empty/missing PT_LOAD ... not page-aligned to 16384 bytes`) or rejection upon Play Console submission.

---

## 2. Root Cause Analysis

### Project Environment Audit (Pre-Fix)
- **Android Gradle Plugin (AGP):** `9.5.2`
- **Gradle Version:** `9.6.0`
- **Kotlin Version:** `2.2.10`
- **Compile / Target SDK:** `37` (Android 15+)
- **Minimum SDK:** `24` (Android 7.0)
- **NDK Version:** `28.2.13676358` (installed under Android SDK)
- **C/C++ Native Code:** None in project source; all `.so` binaries originate from external AAR dependencies.

### Incompatible Artifact Identification
Inspection of `H:\photo_app\app\build.gradle.kts` revealed a direct dependency on:
```kotlin
implementation("org.tensorflow:tensorflow-lite:2.16.1")
```
When analyzing the native shared library extracted from `lib/arm64-v8a/libtensorflowlite_jni.so` using `llvm-readelf -l`:
```text
LOAD           0x000000 0x0000000000000000 0x0000000000000000 0x333e90 0x333e90 R E 0x1000
LOAD           0x334000 0x0000000000334000 0x0000000000334000 0x006378 0x006378 RW  0x1000
LOAD           0x33a378 0x000000000033b378 0x000000000033b378 0x003b80 0x0107e8 RW  0x1000
```
Notice the `Align` field: **`0x1000` (4096 bytes / 4 KB)**. The prebuilt binaries packaged in the legacy `org.tensorflow:tensorflow-lite` series (including `2.16.1` and `2.17.0`) were built prior to Google's 16 KB toolchain migration and lack 16 KB ELF segment alignment.

---

## 3. Changes Implemented

### 3.1 Migration from Legacy TensorFlow Lite to Google AI Edge LiteRT
Google rebranded and evolved TensorFlow Lite into **LiteRT** under the `com.google.ai.edge.litert` namespace. LiteRT releases (specifically `1.4.0` and newer) recompiled all underlying native binaries (`libtensorflowlite_jni.so`) with `max-page-size=16384` (`0x4000`) alignment while preserving backward compatibility with `org.tensorflow.lite.Interpreter`.

**`app/build.gradle.kts`:**
```diff
-   implementation("org.tensorflow:tensorflow-lite:2.16.1")
+   implementation("com.google.ai.edge.litert:litert:1.4.0")
```

### 3.2 Deprecated Option Cleanup
In `app/src/main/java/com/example/photo/engine/ai/VisionModelComponents.kt`, the NNAPI delegate configuration flag `useNNAPI = false` was removed, as NNAPI was deprecated by Google in Android 13/15 and removed from LiteRT in favor of CPU multi-threading and specialized accelerator runtimes:
```diff
    val options = Interpreter.Options().apply {
        setNumThreads(2) // 2 threads for balanced performance and thermal stability
-       useNNAPI = false // Avoid driver fragmentation on low-end chipsets
    }
```

### 3.3 Database Resilience (FTS5 with FTS4 Fallback)
During device startup verification on real OEM firmware (Android 15), SQLite initialization showed that some vendor builds compile SQLite without `SQLITE_ENABLE_FTS5`. Updated `PhotoDatabaseHelper.kt` to attempt FTS5 and gracefully fall back to FTS4, preventing database creation failures while maintaining full-text search capability.

---

## 4. Native Libraries Audit (Before vs. After)

All `.so` binaries packaged in the APK across all ABIs were extracted and verified using `llvm-readelf -l`:

| ABI | Shared Library (`.so`) | Origin Dependency | Before Alignment | After Alignment | Status |
| :--- | :--- | :--- | :---: | :---: | :---: |
| **arm64-v8a** | `libtensorflowlite_jni.so` | `com.google.ai.edge.litert:litert` | `0x1000` (4 KB) | **`0x4000` (16 KB)** | **COMPLIANT** |
| **arm64-v8a** | `libandroidx.graphics.path.so` | `androidx.graphics:graphics-path` | `0x4000` (16 KB) | **`0x4000` (16 KB)** | **COMPLIANT** |
| **arm64-v8a** | `libmlkit_google_ocr_pipeline.so` | `com.google.mlkit:text-recognition` | `0x4000` (16 KB) | **`0x4000` (16 KB)** | **COMPLIANT** |
| **x86_64** | `libtensorflowlite_jni.so` | `com.google.ai.edge.litert:litert` | `0x1000` (4 KB) | **`0x4000` (16 KB)** | **COMPLIANT** |
| **x86_64** | `libandroidx.graphics.path.so` | `androidx.graphics:graphics-path` | `0x4000` (16 KB) | **`0x4000` (16 KB)** | **COMPLIANT** |
| **x86_64** | `libmlkit_google_ocr_pipeline.so` | `com.google.mlkit:text-recognition` | `0x4000` (16 KB) | **`0x4000` (16 KB)** | **COMPLIANT** |
| **armeabi-v7a** | `libtensorflowlite_jni.so` | `com.google.ai.edge.litert:litert` | `0x1000` (4 KB) | `0x4000` (16 KB) | 32-bit (N/A) |
| **armeabi-v7a** | `libandroidx.graphics.path.so` | `androidx.graphics:graphics-path` | `0x4000` (16 KB) | `0x4000` (16 KB) | 32-bit (N/A) |
| **armeabi-v7a** | `libmlkit_google_ocr_pipeline.so` | `com.google.mlkit:text-recognition` | `0x1000` (4 KB) | `0x1000` (4 KB) | 32-bit (N/A) |
| **x86** | `libtensorflowlite_jni.so` | `com.google.ai.edge.litert:litert` | `0x1000` (4 KB) | `0x4000` (16 KB) | 32-bit (N/A) |
| **x86** | `libandroidx.graphics.path.so` | `androidx.graphics:graphics-path` | `0x4000` (16 KB) | `0x4000` (16 KB) | 32-bit (N/A) |
| **x86** | `libmlkit_google_ocr_pipeline.so` | `com.google.mlkit:text-recognition` | `0x1000` (4 KB) | `0x1000` (4 KB) | 32-bit (N/A) |

*(Note: Android's 16 KB page size requirement strictly applies to 64-bit architectures `arm64-v8a` and `x86_64`; 32-bit ABIs do not support 16 KB kernels).*

### Detailed ELF LOAD Header for `lib/arm64-v8a/libtensorflowlite_jni.so` (Post-Fix)
```text
Type           Offset   VirtAddr           PhysAddr           FileSiz  MemSiz   Flg Align
LOAD           0x000000 0x0000000000000000 0x0000000000000000 0x40d790 0x40d790 R E 0x4000
LOAD           0x410000 0x0000000000410000 0x0000000000410000 0x009198 0x009198 RW  0x4000
LOAD           0x419198 0x000000000041d198 0x000000000041d198 0x0052b8 0x02b748 RW  0x4000
```
- **Virtual Address:** Aligned to `0x4000` (16,384 bytes).
- **Physical Address:** Aligned to `0x4000`.
- **Align Parameter:** `0x4000` (16 KB).

---

## 5. Verification Results

| Verification | Result | Notes |
| :--- | :---: | :--- |
| **Debug APK build** | **PASS** | `app-debug.apk` built successfully via `./gradlew assembleDebug` |
| **Release build** | **PASS** | `app-release-unsigned.apk` built successfully via `./gradlew assembleRelease` (R8 minified) |
| **AAB build** | **PASS** | `app-release.aab` generated successfully via `./gradlew bundleRelease` (40.4 MB) |
| **ZIP alignment** | **PASS** | Verified with `zipalign -c -P 16 -v 4` on both debug and release APKs (all entries 16 KB aligned) |
| **ELF LOAD alignment** | **PASS** | Verified with NDK `llvm-readelf -l` (all 64-bit `.so` files have `Align 0x4000`) |
| **TensorFlow Lite inference** | **PASS** | 40/40 unit and integration tests passing; feature embeddings and cosine similarity intact |
| **OCR** | **PASS** | ML Kit OCR pipeline fully operational in automated test suite |
| **App startup** | **PASS** | Installed and launched on connected physical device (`V2315`, Android 15, `arm64-v8a`) |
| **16 KB device/emulator testing** | **NOT TESTED** | Physical test device has 4 KB pages (`getconf PAGE_SIZE` = 4096); 16 KB emulator unavailable |

---

## 6. Remaining Issues & Limitations

1. **Hardware 16 KB Kernel Runtime Execution:**
   - The connected physical testing device (`vivo V2315`) operates with standard 4 KB page sizes (`PAGE_SIZE = 4096`).
   - While the ELF binary layout and APK zip alignment have been verified using LLVM and Android SDK build-tools, physical execution on a device or emulator running a 16 KB kernel has not yet occurred due to environment hardware availability.
2. **Production Release Keystore:**
   - The release APK (`app-release-unsigned.apk`) and App Bundle (`app-release.aab`) are generated and optimized with R8, but remain unsigned pending client production signing credentials.

---

## 7. Final Status

**BUILD FIXED — RUNTIME VERIFICATION PENDING**
