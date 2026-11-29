#!/system/bin/sh
SKIPUNZIP=1

ui_print "****************************************"
ui_print "  Android Virtual Camera (Magisk)       "
ui_print "****************************************"

if [ "$IS64BIT" = false ]; then
  abort "! Modul ini hanya mendukung arsitektur 64-bit (arm64-v8a)."
fi

if [ "$ARCH" != "arm64" ]; then
  abort "! Arsitektur tidak didukung: $ARCH (butuh arm64)."
fi

if [ "$API" -lt 29 ]; then
  abort "! Android API minimal 29 (Android 10). Terdeteksi API $API."
fi

ui_print "- Mengekstrak file modul ke $MODPATH..."
unzip -o "$ZIPFILE" -x 'META-INF/*' -d "$MODPATH" >&2

if [ ! -f "$MODPATH/system/lib64/libvirtualcamera.so" ]; then
  ui_print "! Peringatan: system/lib64/libvirtualcamera.so belum dikompilasi."
  ui_print "! Jalankan ./build_magisk.sh dengan NDK sebelum mem-flash."
fi

ui_print "- Menyiapkan direktori penyimpanan video & konfigurasi..."
mkdir -p /data/local/tmp/virtual_cam
set_perm /data/local/tmp/virtual_cam 0 0 0755
if [ ! -f /data/local/tmp/virtual_cam_config.json ] && [ -f "$MODPATH/system/etc/virtual_cam_config.json" ]; then
  cp "$MODPATH/system/etc/virtual_cam_config.json" /data/local/tmp/virtual_cam_config.json
  set_perm /data/local/tmp/virtual_cam_config.json 0 0 0644
fi

ui_print "- Mengatur permission file..."
set_perm_recursive "$MODPATH" 0 0 0755 0644
set_perm "$MODPATH/service.sh" 0 0 0755
if [ -f "$MODPATH/system/lib64/libvirtualcamera.so" ]; then
  set_perm "$MODPATH/system/lib64/libvirtualcamera.so" 0 0 0644
fi
if [ -f "$MODPATH/system/etc/virtual_cam_config.json" ]; then
  set_perm "$MODPATH/system/etc/virtual_cam_config.json" 0 0 0644
fi

ui_print "- Instalasi selesai. Reboot untuk mengaktifkan modul."
