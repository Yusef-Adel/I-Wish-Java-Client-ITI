#!/usr/bin/env bash
set -euo pipefail

# JavaFX 21.0.9 media on Linux bundles libavplugin-ffmpeg-56..60.
# On newer distros (e.g. Ubuntu 26.04 with FFmpeg 8 / libavformat.so.62),
# point LD_LIBRARY_PATH at an isolated symlink directory containing only
# FFmpeg 6.x (.so.60) libraries from the gnome-46-2404 / mesa-2404 snaps.

LIB_DIR="${IWISH_FFMPEG60_DIR:-$HOME/.local/lib/iwish-ffmpeg60}"
SNAP_GNOME="/snap/gnome-46-2404/current/usr/lib/x86_64-linux-gnu"
SNAP_MESA="$(ls -d /snap/mesa-2404/*/usr/lib/x86_64-linux-gnu 2>/dev/null | sort -V | tail -n 1 || true)"

if ! ldconfig -p 2>/dev/null | grep -q 'libavformat\.so\.60'; then
  if [ -d "$SNAP_GNOME" ] && [ -f "$SNAP_GNOME/libavformat.so.60" ] && [ -n "$SNAP_MESA" ]; then
    mkdir -p "$LIB_DIR"
    for lib in \
      libavformat.so.60 \
      libavcodec.so.60 \
      libavutil.so.58 \
      libswresample.so.4 \
      libSvtAv1Enc.so.1 \
      libbluray.so.2 \
      libjxl.so.0.7 \
      libjxl_threads.so.0.7 \
      librav1e.so.0 \
      libssh-gcrypt.so.4 \
      libtheoradec.so.1 \
      libtheoraenc.so.1 \
      libudfread.so.0 \
      libvpx.so.9 \
      libx264.so.164 \
      libx265.so.199; do
      if [ -e "$SNAP_GNOME/$lib" ]; then
        ln -sf "$SNAP_GNOME/$lib" "$LIB_DIR/$lib"
      fi
    done
    for lib in libxml2.so.2 libicuuc.so.74 libicudata.so.74; do
      if [ -e "$SNAP_MESA/$lib" ]; then
        ln -sf "$SNAP_MESA/$lib" "$LIB_DIR/$lib"
      fi
    done
    export LD_LIBRARY_PATH="$LIB_DIR${LD_LIBRARY_PATH:+:$LD_LIBRARY_PATH}"
  else
    echo "Warning: libavformat.so.60 not found on host or in gnome-46-2404/mesa-2404 snaps." >&2
    echo "Gift video playback requires FFmpeg 6.x (libavformat.so.60 / libavcodec.so.60) with JavaFX 21.0.9." >&2
  fi
fi

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
cd "$SCRIPT_DIR/.."
exec ./mvnw javafx:run "$@"
