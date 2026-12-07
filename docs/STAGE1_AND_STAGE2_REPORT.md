# CUZZ IV — Stage 1 & Stage 2 Engineering Report

## Stage 1: Verified Original Engine Inspection (`vaduur/LibertyRecompAndroid`)

Inspected directly from `https://github.com/vaduur/LibertyRecompAndroid` (upstream `OZORDI/LibertyRecomp` + `rexglue-sdk`):

1. **License & Provenance**
   - Engine & Android port: **GNU General Public License v3.0 (GPLv3)** (`COPYING` preserved in repo root).
   - Vulkan driver proxy (`os/android/native/driver_proxy.cpp`): **MIT** (from `andrewnakas/skate3-android` / `AlanConstantino/skate3-pocket`).
   - Adreno driver loader (`libadrenotools` + `linkernsbypass`): **BSD-2-Clause** (from `bylaws/libadrenotools`).
   - Provenance preserved verbatim in `THIRD_PARTY_PROVENANCE.md`.

2. **Engine Architecture & Native Libraries (`arm64-v8a`)**
   - `libmain.so`: Statically recompiled Xbox 360 GTA IV PowerPC -> C++ (`gta4-recomp`) + SDL3 `SDL_main` + hooks (`-O3`, ThinLTO, `-Bsymbolic-functions`, 16 KB page alignment).
   - `librexruntime.so`: ReXGlue Xbox 360 kernel, `ASharedMemory` guest memory, `AAudio`, threading.
   - `librexgpu-gta4-native.so`: Native Vulkan 1.2 renderer (`gta4_native`).
   - `libliberty_install.so`: Xbox 360 `.iso` + Title Update 8 (`default.xexp` / STFS) + TLAD/TBOGT DLC inspector/installer (`Java_com_libertyrecomp_Installer_*`).
   - `libSDL3.so`: SDL3 Android activity, controller/touch input, audio (requires matching SDL3 Java sources).
   - `libc++_shared.so`: Android NDK r29 (`29.0.14206865`) C++ runtime (required for `std::jthread`).
   - `libvulkan.so`, `libmain_hook.so`, `libhook_impl.so`, `libc11_threads_compat.so`: `libadrenotools` Vulkan proxy loading bundled Mesa Turnip 26.3.0-R6 (`turnip-r6.zip`) or system/custom Vulkan drivers.

3. **Target Device Findings: OPPO F21 Pro 4G (Snapdragon 680 / Adreno 610 / 8 GB RAM / Android 14)**
   - **CRITICAL CPU ISA HAZARD (`ARMv8.0-A` vs `ARMv8.2-A`)**:
     - Upstream `build_native.sh` compiles with `-march=armv8.2-a -fno-emulated-tls`, emitting inline LSE atomic instructions (`FEAT_LSE`).
     - Snapdragon 680 (`SM6225`) uses **Kryo 265 (Cortex-A73 + Cortex-A53)**, which is **ARMv8.0-A** without `FEAT_LSE`.
     - An unmodified upstream binary crashes immediately with `SIGILL` on ARMv8.0-A CPUs. Stage 2's cloud build supports both `armv8.2-a` (Stage 3 unmodified parity) and `armv8-a` (`-march=armv8-a -fno-emulated-tls -mno-outline-atomics`) for Snapdragon 680 compatibility.
   - **GPU Reality (Adreno 610)**:
     - Stock Qualcomm driver exposes Vulkan 1.1; the renderer strictly requires **Vulkan 1.2**.
     - `libadrenotools` + Mesa Turnip targets Adreno 6xx/7xx via `/dev/kgsl-3d0`, with **Adreno 610 classified as Experimental** by upstream (`README.md`: "Low-end Adreno 6xx parts (610/618/619) should start, but expect them to be far too slow").
     - Smooth 60 FPS cannot be expected or promised on Snapdragon 680 / Adreno 610.

4. **Required User-Supplied Game Files**
   - Legally obtained Xbox 360 retail disc `.iso` (USA NTSC-U verified) + Title Update 8 (`0.0.8.5`, STFS or `default.xexp`). PC/Steam GTA IV files are incompatible.

---

## Stage 2: Reproducible Cloud Linux Build (Mobile-Only Workflow)

Upstream scripts (`os/android/scripts/*.sh`) only supported Windows Git Bash (`cygpath`, `dxc.exe`, `glslangValidator.exe`). Stage 2 provides full Linux x86_64 equivalents:

- `scripts/cloud/env_linux.sh`: Defines NDK r29 (`29.0.14206865`), `CPU_ISA_PROFILE` (`armv8.2-a` or `armv8-a`), and staging directories.
- `scripts/cloud/setup_host_tools_linux.sh`: Fetches Linux `dxc` (`v1.9.2609`), `glslang` (`16.6.0`), and verifies NDK `spirv-val`.
- `scripts/cloud/build_engine_linux.sh`: Clones/initializes `tools/setup_repo.py`, materializes symlinks, builds `libvulkan.so` driver proxy + `LibertyRecomp` + `liberty_install`, and verifies `SDL_main`, JNI symbols, and ELF `DT_NEEDED` dependencies.
- `.github/workflows/build-cuzz-iv.yml`: One-tap `workflow_dispatch` GitHub Actions pipeline runnable directly from a phone browser/GitHub app to compile Stage 3 unmodified engine libs and Stage 4+ CUZZ IV ARM64 `.apk` artifacts.
