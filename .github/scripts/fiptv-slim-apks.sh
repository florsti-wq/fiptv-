#!/usr/bin/env bash
# Macht aus fiptv.apk je eine kleine APK pro Gerätetyp und signiert sie mit demselben Schlüssel.
# Braucht ANDROID_HOME, FIPTV_KEYSTORE (Datei) und FIPTV_KEYSTORE_PASSWORD.
set -euo pipefail
tools=$(find "$ANDROID_HOME/build-tools" -mindepth 1 -maxdepth 1 -type d | sort -V | tail -n1)
cert() { "$tools/apksigner" verify --print-certs "$1" 2>/dev/null | grep -oiE 'certificate SHA-256 digest: [0-9a-f]{64}' | tr 'A-Z' 'a-z' | sort -u; }
want=$(cert fiptv.apk)
echo "Zertifikat fiptv.apk: $want"
for abi in arm64-v8a armeabi-v7a; do
  out="fiptv-$abi.apk"
  rm -f slim.apk "$out"
  cp fiptv.apk slim.apk
  mapfile -t other < <(unzip -Z1 slim.apk 'lib/*' | grep -v "^lib/$abi/")
  zip -q -d slim.apk "${other[@]}"
  "$tools/zipalign" -P 16 -f 4 slim.apk "$out"
  "$tools/apksigner" sign --ks "$FIPTV_KEYSTORE" --ks-key-alias fiptv \
    --ks-pass env:FIPTV_KEYSTORE_PASSWORD --key-pass env:FIPTV_KEYSTORE_PASSWORD "$out"
  "$tools/zipalign" -c -P 16 4 "$out"
  "$tools/apksigner" verify "$out" > /dev/null 2>&1
  have=$(cert "$out")
  echo "Zertifikat $out: $have"
  if [ -z "$want" ] || [ "$want" != "$have" ]; then
    echo "::error::Signatur von $abi weicht ab"
    "$tools/apksigner" verify --verbose --print-certs fiptv.apk 2>/dev/null | grep -v WARNING | head -20
    "$tools/apksigner" verify --verbose --print-certs "$out" 2>/dev/null | grep -v WARNING | head -20
    exit 1
  fi
  unzip -Z1 "$out" 'lib/*' | cut -d/ -f2 | sort | uniq -c
done
rm -f slim.apk ./*.idsig
ls -lh fiptv*.apk
