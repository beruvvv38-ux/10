#!/usr/bin/env bash
# Reproducible Linux build script for LibertyRecompAndroid (Stage 3 unmodified + Stage 4 staging).
# Preserves GPLv3 licensing and upstream native engine integrity.
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/env_linux.sh"

JOBS="${1:-$(nproc)}"
[ -d "$ANDROID_NDK" ] || { echo "!! Android NDK $NDK_VER not found at $ANDROID_NDK"; exit 1; }
[ -d "$REPO_ENGINE/.git" ] || { echo "!! Engine repo not cloned at $REPO_ENGINE"; exit 1; }

cd "$REPO_ENGINE"

echo "== [1/6] Initializing pinned submodules and reviewed dependency patches"
python3 "$REPO_ENGINE/tools/setup_repo.py"
python3 "$ENGINE_APP_DIR/scripts/materialize_symlinks.py"

echo "== [2/6] Setting up Linux host shader tools"
bash "$SCRIPT_DIR/setup_host_tools_linux.sh"

echo "== [3/6] Building Vulkan driver proxy + libadrenotools hooks"
PROXY_OUT="$REPO_ENGINE/out/build/android-driver-proxy"
cmake -S "$ENGINE_APP_DIR/native" -B "$PROXY_OUT" -G Ninja \
  -DCMAKE_TOOLCHAIN_FILE="$ANDROID_NDK/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-28 \
  -DANDROID_STL=c++_static \
  -DCMAKE_BUILD_TYPE=Release
cmake --build "$PROXY_OUT" -j"$JOBS"

mkdir -p "$ENGINE_JNILIBS"
for lib in libvulkan.so libmain_hook.so libhook_impl.so libc11_threads_compat.so; do
  found="$(find "$PROXY_OUT" -name "$lib" -type f | head -n 1)"
  [ -n "$found" ] || { echo "!! Missing built driver proxy library: $lib"; exit 1; }
  "$NDK_BIN/llvm-strip" --strip-unneeded -o "$ENGINE_JNILIBS/$lib" "$found"
done

echo "== [4/6] Configuring LibertyRecomp engine ($CPU_ISA_PROFILE, $BUILD_TYPE)"
if [ "$CPU_ISA_PROFILE" = "armv8-a" ]; then
  CPU_FLAGS="-march=armv8-a -fno-emulated-tls -mno-outline-atomics"
else
  CPU_FLAGS="-march=armv8.2-a -fno-emulated-tls"
fi

cmake -S "$REPO_ENGINE" -B "$ENGINE_BUILD_DIR" -G Ninja \
  -DCMAKE_C_FLAGS="$CPU_FLAGS" \
  -DCMAKE_CXX_FLAGS="$CPU_FLAGS" \
  -DCMAKE_TOOLCHAIN_FILE="$REPO_ENGINE/toolchains/android.cmake" \
  -DANDROID_NDK="$ANDROID_NDK" \
  -DANDROID_ABI=arm64-v8a \
  -DANDROID_PLATFORM=android-28 \
  -DANDROID_STL=c++_shared \
  -DLIBERTY_RECOMP_TARGET_PLATFORM=android \
  -DLIBERTY_RECOMP_ANDROID_RUNTIME_ASSETS=ON \
  -DCMAKE_BUILD_TYPE="$BUILD_TYPE" \
  -DCMAKE_POLICY_VERSION_MINIMUM=3.5 \
  -DREXGLUE_ENABLE_TRACY=OFF \
  -DGTA4_NATIVE_SPIRV_VAL="$ANDROID_NDK/shader-tools/$HOST_TAG/spirv-val" \
  -DGTA4_NATIVE_GLSLANG_VALIDATOR="$REPO_ENGINE/out/host-tools/glslang/bin/glslangValidator" \
  -DGTA4_NATIVE_DXC_LIBRARY_PATH="$REPO_ENGINE/out/host-tools/dxc/lib"

DIRECT_CALLS="$REPO_ENGINE/glue/rexglue-sdk-main/gta4-recomp/tools/direct_calls.py"
if [ "$DIRECT_CALLS_ENABLE" = "1" ]; then
  python3 "$DIRECT_CALLS" apply
else
  python3 "$DIRECT_CALLS" undo
fi

echo "== [5/6] Compiling LibertyRecomp + liberty_install + rexruntime + gta4-native + SDL3"
python3 "$REPO_ENGINE/glue/rexglue-sdk-main/gta4-recomp/tools/check_hack_registry.py"
cmake --build "$ENGINE_BUILD_DIR" --target LibertyRecomp -- -j"$JOBS"

echo "== [6/6] Staging and verifying ELF libraries"
rm -f "$ENGINE_JNILIBS"/libmain.so "$ENGINE_JNILIBS"/libliberty_install.so \
      "$ENGINE_JNILIBS"/librexruntime.so "$ENGINE_JNILIBS"/librexgpu-*.so \
      "$ENGINE_JNILIBS"/libSDL3.so "$ENGINE_JNILIBS"/libc++_shared.so

for so in "$ENGINE_BUILD_DIR"/glue/gta4-recomp/libmain.so \
          "$ENGINE_BUILD_DIR"/glue/gta4-recomp/libliberty_install.so \
          "$REX_OUT_DIR"/librexruntime.so \
          "$REX_OUT_DIR"/librexgpu-*.so \
          "$REX_OUT_DIR"/libSDL3.so; do
  [ -f "$so" ] || continue
  if [ "$STRIP" = "1" ]; then
    "$NDK_BIN/llvm-strip" --strip-unneeded -o "$ENGINE_JNILIBS/$(basename "$so")" "$so"
  else
    cp "$so" "$ENGINE_JNILIBS/"
  fi
done
cp "$NDK_SYSROOT_LIB/libc++_shared.so" "$ENGINE_JNILIBS/"

NM_OUT="$(mktemp)"
"$NDK_BIN/llvm-nm" --defined-only "$ENGINE_BUILD_DIR/glue/gta4-recomp/libmain.so" > "$NM_OUT"
python3 "$DIRECT_CALLS" check "$NM_OUT"
rm -f "$NM_OUT"

"$NDK_BIN/llvm-nm" -D --defined-only "$ENGINE_JNILIBS/libmain.so" | grep -E ' SDL_main$' >/dev/null
"$NDK_BIN/llvm-nm" -D --defined-only "$ENGINE_JNILIBS/libliberty_install.so" | grep -E ' Java_com_libertyrecomp_Installer_nativeInstall$' >/dev/null

for so in "$ENGINE_JNILIBS"/*.so; do
  for need in $("$NDK_BIN/llvm-readelf" -d "$so" | sed -n 's/.*Shared library: \[\(.*\)\]/\1/p'); do
    case "$need" in
      libc.so|libm.so|libdl.so|liblog.so|libandroid.so|libvulkan.so|libEGL.so|libGLESv2.so|libGLESv3.so|libOpenSLES.so|libaaudio.so|libz.so|libmediandk.so|libnativewindow.so|libjnigraphics.so) ;;
      *) [ -f "$ENGINE_JNILIBS/$need" ] || { echo "!! $(basename "$so") needs missing $need"; exit 1; } ;;
    esac
  done
done

echo "== Staging Resources"
RES="$ENGINE_ASSETS/Resources"
rm -rf "$RES"
mkdir -p "$RES/button_prompts"
cp -r "$REPO_ENGINE/LibertyRecompLib/font_atlases" "$RES/"
cp -r "$REPO_ENGINE/LibertyRecompLib/private/button_prompts/." "$RES/button_prompts/"
[ -f "$REPO_ENGINE/LibertyRecompLib/aes_key.bin" ] && cp "$REPO_ENGINE/LibertyRecompLib/aes_key.bin" "$RES/"

ls -lh "$ENGINE_JNILIBS"
