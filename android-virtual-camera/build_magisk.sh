#!/usr/bin/env bash
set -euo pipefail

ROOT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
BUILD_DIR="${ROOT_DIR}/build/arm64-v8a"
OUT_DIR="${ROOT_DIR}/out"
MAGISK_DIR="${ROOT_DIR}/magisk-module"
ABI="arm64-v8a"
API_LEVEL="${API_LEVEL:-29}"

NDK_DIR="${ANDROID_NDK_HOME:-${ANDROID_NDK_ROOT:-}}"
if [[ -z "${NDK_DIR}" ]]; then
  if [[ -n "${ANDROID_SDK_ROOT:-}" && -d "${ANDROID_SDK_ROOT}/ndk" ]]; then
    NDK_DIR="$(find "${ANDROID_SDK_ROOT}/ndk" -maxdepth 1 -mindepth 1 -type d | sort -V | tail -n 1)"
  fi
fi

if [[ -z "${NDK_DIR}" || ! -f "${NDK_DIR}/build/cmake/android.toolchain.cmake" ]]; then
  echo "[ERROR] Android NDK tidak ditemukan. Set ANDROID_NDK_HOME atau ANDROID_NDK_ROOT terlebih dahulu."
  exit 1
fi

echo "[*] Menggunakan NDK: ${NDK_DIR}"
echo "[*] Kompilasi ${ABI} (Android API ${API_LEVEL})..."

rm -rf "${BUILD_DIR}"
mkdir -p "${BUILD_DIR}" "${OUT_DIR}" "${MAGISK_DIR}/system/lib64"

GENERATOR_ARGS=()
if command -v ninja >/dev/null 2>&1; then
  GENERATOR_ARGS=(-G Ninja)
fi

cmake -S "${ROOT_DIR}" -B "${BUILD_DIR}" \
  "${GENERATOR_ARGS[@]}" \
  -DCMAKE_TOOLCHAIN_FILE="${NDK_DIR}/build/cmake/android.toolchain.cmake" \
  -DANDROID_ABI="${ABI}" \
  -DANDROID_PLATFORM="android-${API_LEVEL}" \
  -DCMAKE_BUILD_TYPE=Release

cmake --build "${BUILD_DIR}" --config Release -j"$(nproc 2>/dev/null || echo 4)"

SO_PATH="${BUILD_DIR}/libvirtualcamera.so"
if [[ ! -f "${SO_PATH}" ]]; then
  echo "[ERROR] Gagal menemukan hasil build: ${SO_PATH}"
  exit 1
fi

cp "${SO_PATH}" "${MAGISK_DIR}/system/lib64/libvirtualcamera.so"
chmod 0644 "${MAGISK_DIR}/system/lib64/libvirtualcamera.so"

ZIP_PATH="${OUT_DIR}/android-virtual-camera-magisk.zip"
rm -f "${ZIP_PATH}"

(
  cd "${MAGISK_DIR}"
  zip -r9 "${ZIP_PATH}" . -x "*.DS_Store" -x "system/lib64/.gitkeep"
)

echo "[+] Paket Magisk siap: ${ZIP_PATH}"
