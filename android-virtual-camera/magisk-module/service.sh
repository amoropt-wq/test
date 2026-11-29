#!/system/bin/sh
MODDIR="${0%/*}"
RUNTIME_DIR="/data/local/tmp/virtual_cam"
RUNTIME_CONFIG="/data/local/tmp/virtual_cam_config.json"
DEFAULT_CONFIG="$MODDIR/system/etc/virtual_cam_config.json"

# Tunggu sistem selesai boot
while [ "$(getprop sys.boot_completed)" != "1" ]; do
  sleep 2
done

mkdir -p "$RUNTIME_DIR"
chmod 0755 "$RUNTIME_DIR"

# Salin konfigurasi awal jika belum ada override di /data/local/tmp
if [ ! -f "$RUNTIME_CONFIG" ] && [ -f "$DEFAULT_CONFIG" ]; then
  cp "$DEFAULT_CONFIG" "$RUNTIME_CONFIG"
fi

if [ -f "$RUNTIME_CONFIG" ]; then
  chmod 0644 "$RUNTIME_CONFIG"
fi

log -t VirtualCam "Magisk service initialized (runtime_dir=$RUNTIME_DIR)"
