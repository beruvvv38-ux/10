#!/usr/bin/env bash
# Linux host shader tools setup for gta4-native shader override cache:
#   - DXC v1.9.2609 (linux_dxc_2026_09_28.x86_x64.tar.gz)
#   - glslang 16.6.0 (glslang-16.6.0-linux-x86_64-release.zip)
#   - spirv-val (from Android NDK r29 shader-tools/linux-x86_64)
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
source "$SCRIPT_DIR/env_linux.sh"

DEST="$REPO_ENGINE/out/host-tools"
DXC_URL="https://github.com/microsoft/DirectXShaderCompiler/releases/download/v1.9.2609/linux_dxc_2026_09_28.x86_x64.tar.gz"
GLSLANG_URL="https://github.com/KhronosGroup/glslang/releases/download/16.6.0/glslang-16.6.0-linux-x86_64-release.zip"

mkdir -p "$DEST/dxc" "$DEST/glslang"

if [ ! -f "$DEST/dxc/lib/libdxcompiler.so" ]; then
  echo "== Downloading DXC v1.9.2609 (Linux x86_64)"
  curl -fsSL -o "$DEST/dxc.tar.gz" "$DXC_URL"
  tar -xzf "$DEST/dxc.tar.gz" -C "$DEST/dxc"
  rm -f "$DEST/dxc.tar.gz"
fi

if [ ! -x "$DEST/glslang/bin/glslangValidator" ]; then
  echo "== Downloading glslang 16.6.0 (Linux x86_64)"
  curl -fsSL -o "$DEST/glslang.zip" "$GLSLANG_URL"
  unzip -q -o "$DEST/glslang.zip" -d "$DEST/glslang"
  chmod +x "$DEST/glslang/bin/glslang" || true
  if [ ! -e "$DEST/glslang/bin/glslangValidator" ]; then
    ln -sf glslang "$DEST/glslang/bin/glslangValidator"
  fi
  rm -f "$DEST/glslang.zip"
fi

SPIRV_VAL="$ANDROID_NDK/shader-tools/$HOST_TAG/spirv-val"
if [ ! -x "$SPIRV_VAL" ]; then
  echo "!! spirv-val not found at $SPIRV_VAL"
  exit 1
fi

echo "== Host tools verified:"
ls -la "$DEST/dxc/lib/libdxcompiler.so" "$DEST/glslang/bin/glslangValidator" "$SPIRV_VAL"
"$DEST/glslang/bin/glslangValidator" --version | head -n 1
