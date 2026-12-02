#!/usr/bin/env bash
# Builds the official cloudflared for Android ABIs into app/src/main/jniLibs and applies the DNS patch.
# Usage: scripts/build-cloudflared.sh [version]   (needs Go 1.24+, git, python3)
set -euo pipefail
VER="${1:-2026.11.2}"
ROOT="$(cd "$(dirname "$0")/.." && pwd)"
WORK="$(mktemp -d)"
git clone --depth 1 --branch "$VER" https://github.com/cloudflare/cloudflared.git "$WORK/src"
cd "$WORK/src"
for t in arm64:arm64-v8a: arm:armeabi-v7a:7 amd64:x86_64:; do
  IFS=: read -r ga abi garm <<< "$t"
  echo "== $abi"
  out="$ROOT/app/src/main/jniLibs/$abi/libcloudflared.so"
  mkdir -p "$(dirname "$out")"
  CGO_ENABLED=0 GOOS=linux GOARCH=$ga GOARM=$garm go build -trimpath \
    -ldflags "-s -w -X main.Version=$VER -X main.BuildTime=$(date -u +%Y-%m-%d)" -o "$out" ./cmd/cloudflared
  # Android has no /etc/resolv.conf: point Go's resolver at stdin, which the app fills with nameservers.
  python3 - "$out" <<'PY'
import sys
p = sys.argv[1]; b = open(p, 'rb').read(); n = b.count(b'/etc/resolv.conf')
assert n > 0, 'resolv.conf path not found'
open(p, 'wb').write(b.replace(b'/etc/resolv.conf', b'//proc/self/fd/0')); print('patched', n)
PY
done
echo "Done. Update ENGINE_VERSION in app/build.gradle.kts to $VER."
