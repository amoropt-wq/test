# Android Virtual Camera (NDK + Magisk Module)

Modul native C++ (NDK) dan paket Magisk untuk menyuntikkan stream video MP4 ke buffer kamera Android (`NV12` / `NV21` / `I420`). Proyek ini juga dilengkapi aplikasi pendamping Android (**VirtuCam**) di root repository untuk mengatur konfigurasi JSON, memantau transformasi frame YUV, dan mengekspor paket konfigurasi.

## Struktur Direktori

- `CMakeLists.txt` — Konfigurasi build NDK (`libvirtualcamera.so` tertaut ke `log`, `mediandk`, `android`, `dl`).
- `build_magisk.sh` — Skrip kompilasi `arm64-v8a` dan pengemasan `out/android-virtual-camera-magisk.zip`.
- `magisk-module/` — Template modul Magisk siap flash (`module.prop`, `customize.sh`, `service.sh`, `sepolicy.rule`, `system/etc/virtual_cam_config.json`).
- `src/` — Implementasi native C++17 (`ConfigManager`, `MediaCodecDecoder`, `YuvFrameConverter`, `HookEngine`, `CameraStreamInjector`, `LibraryEntry`).

## Cara Build & Instalasi

1. Pastikan Android NDK (r25+) dan `cmake` + `zip` tersedia.
2. Jalankan skrip build:
   ```bash
   export ANDROID_NDK_HOME=/path/to/android-ndk
   chmod +x build_magisk.sh
   ./build_magisk.sh
   ```
3. Flash `out/android-virtual-camera-magisk.zip` melalui **Magisk Manager** lalu reboot perangkat.
4. Salin video MP4 uji ke `/data/local/tmp/virtual_cam.mp4` dan sesuaikan `/data/local/tmp/virtual_cam_config.json` (atau `/system/etc/virtual_cam_config.json`).

## Format `virtual_cam_config.json`

```json
{
  "enabled": true,
  "video_path": "/data/local/tmp/virtual_cam.mp4",
  "loop": true,
  "mirror": false,
  "flip_vertical": false,
  "rotation_deg": 0,
  "scale_mode": "crop",
  "target_fps": 30,
  "target_width": 1280,
  "target_height": 720,
  "yuv_format": "NV21",
  "log_verbose": false
}
```

`ConfigManager` melakukan polling `stat()` terhadap `/data/local/tmp/virtual_cam_config.json` terlebih dahulu (agar bisa diubah tanpa remount `/system`), lalu fallback ke `/system/etc/virtual_cam_config.json`.

## Limitasi Treble, Camera HAL3 & SELinux

1. **Project Treble & Isolasi Proses (`cameraserver` vs `hal_camera_default`)**:
   Sejak Android 8+ (Treble), layanan kamera terpisah menjadi proses framework (`/system/bin/cameraserver`) dan proses HAL vendor (`/vendor/bin/hw/android.hardware.camera.provider*`). Library yang dimuat di ruang proses aplikasi (`LD_PRELOAD` atau Zygisk pada app target) mengintersep `libcamera2ndk.so` / `ANativeWindow_lock` / `queueBuffer` milik aplikasi, sedangkan injeksi tingkat sistem di `cameraserver` membutuhkan injeksi ke namespace proses tersebut (mis. via Zygisk/riil loader atau wrapper HAL).
2. **SELinux (`sepolicy.rule`)**:
   Proses kamera berjalan di domain terbatas (`cameraserver`, `hal_camera_default`, atau `untrusted_app`). Akses baca terhadap MP4 di `/sdcard/` sering diblokir oleh Fuse/Scoped Storage & SELinux. Letakkan file MP4 di `/data/local/tmp/virtual_cam.mp4` dengan permission `0644` atau sesuaikan `sepolicy.rule`.
3. **Format Buffer & Stride**:
   Beberapa perangkat menggunakan alignment stride kelipatan 64/128 byte atau format vendor-specific (`HAL_PIXEL_FORMAT_IMPLEMENTATION_DEFINED`). `YuvFrameConverter` menangani konversi `I420`, `NV12`, dan `NV21` dengan `row_stride` dinamis.

## Debugging

Pantau log native dari NDK dengan tag `VirtualCam`:

```bash
adb logcat -s VirtualCam:V
```

Periksa status SELinux denial bila video gagal dibuka:

```bash
adb shell dmesg | grep -i avc
```
