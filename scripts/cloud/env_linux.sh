#!/usr/bin/env bash
# Linux cloud build environment configuration for LibertyRecompAndroid + CUZZ IV.
# Adapted from os/android/scripts/env.sh (GPLv3) for Ubuntu x86_64 CI / cloud shells.

export REPO_ENGINE="${REPO_ENGINE:-$(pwd)/engine-src}"
export CUZZ_ROOT="${CUZZ_ROOT:-$(pwd)}"
export ANDROID_HOME="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-/opt/android/sdk}}"
export ANDROID_SDK_ROOT="$ANDROID_HOME"

export NDK_VER="${NDK_VER:-29.0.14206865}"
export ANDROID_NDK="${ANDROID_NDK:-$ANDROID_HOME/ndk/$NDK_VER}"

export HOST_TAG="linux-x86_64"
export NDK_BIN="$ANDROID_NDK/toolchains/llvm/prebuilt/$HOST_TAG/bin"
export NDK_SYSROOT_LIB="$ANDROID_NDK/toolchains/llvm/prebuilt/$HOST_TAG/sysroot/usr/lib/aarch64-linux-android"

export BUILD_TYPE="${BUILD_TYPE:-RelWithDebInfo}"
case "$BUILD_TYPE" in
  Release) _build_suffix="-release" ;;
  *)       _build_suffix="" ;;
esac

export ENGINE_BUILD_DIR="${ENGINE_BUILD_DIR:-$REPO_ENGINE/out/build/android-arm64$_build_suffix}"
export REX_OUT_DIR="$REPO_ENGINE/glue/rexglue-sdk-main/out/linux-arm64"
export ENGINE_APP_DIR="$REPO_ENGINE/os/android"
export ENGINE_JNILIBS="$ENGINE_APP_DIR/app/src/main/jniLibs/arm64-v8a"
export ENGINE_ASSETS="$ENGINE_APP_DIR/app/src/main/assets"

# CPU ISA profile:
# - armv8.2-a: Unmodified upstream LibertyRecompAndroid (requires FEAT_LSE; crashes with SIGILL on Snapdragon 680)
# - armv8-a:   Snapdragon 680 / OPPO F21 Pro 4G compatible (Cortex-A73/A53 ARMv8.0-A)
export CPU_ISA_PROFILE="${CPU_ISA_PROFILE:-armv8.2-a}"
export STRIP="${STRIP:-1}"
export DIRECT_CALLS_ENABLE="${DIRECT_CALLS_ENABLE:-0}"
