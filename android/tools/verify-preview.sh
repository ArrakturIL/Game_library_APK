#!/usr/bin/env bash
# Check the actual published artifacts, not the Gradle configuration.
set -euo pipefail
sdk="${ANDROID_SDK_ROOT:-${ANDROID_HOME:?Android SDK required}}"
bt="$sdk/build-tools/35.0.0"
dir="${1:?APK directory required}"
code="${2:?Android versionCode required}"
version="${3:?Version name required}"
cert="${4:?Expected SHA-256 signing certificate required}"
flavors=(compose godot)
case "${5:-both}" in
  compose) flavors=(compose) ;;
  godot) flavors=(godot) ;;
  both) ;;
  *) echo "Expected compose, godot, or both" >&2; exit 1 ;;
esac
for flavor in "${flavors[@]}"; do
  apk="$dir/nastolki-$flavor-preview.apk"
  test -s "$apk" || { echo "Missing preview APK: $apk" >&2; exit 1; }
  "$bt/zipalign" -c -P 16 4 "$apk" >/dev/null
  signed="$("$bt/apksigner" verify --verbose --print-certs "$apk")"
  grep -Fq "Verified using v2 scheme (APK Signature Scheme v2): true" <<<"$signed"
  grep -Fxq "Signer #1 certificate SHA-256 digest: $cert" <<<"$signed"
  info="$("$bt/aapt2" dump badging "$apk")"
  grep -Fq "package: name='app.nastolki.prototype.$flavor.preview' versionCode='$code' versionName='$version'" <<<"$info"
  grep -Fq 'launchable-activity:' <<<"$info"
  if grep -q 'application-debuggable' <<<"$info"; then
    echo "Preview unexpectedly debuggable" >&2
    exit 1
  fi
  if [[ "$flavor" == compose && "$code" -ge 108 ]]; then
    grep -Fq "uses-permission: name='android.permission.INTERNET'" <<<"$info"
  elif grep -Fq 'android.permission.INTERNET' <<<"$info"; then
    echo "This offline preview must not request internet access" >&2
    exit 1
  fi
  printf '%s: %s (%s), correct signature and launcher\n' "$flavor" "$version" "$code"
done
if [[ "${5:-}" == compose ]]; then exit 0; fi
python3 "$(dirname "$0")/verify-godot-launch.py" "$dir/nastolki-godot-preview.apk"
grep -Fq "'arm64-v8a'" <<<"$("$bt/aapt2" dump badging "$dir/nastolki-godot-preview.apk")"
scratch="$(mktemp -d)"
trap 'rm -rf "$scratch"' EXIT
unzip -p "$dir/nastolki-godot-preview.apk" assets/case.pck > "$scratch/case.pck"
"${GODOT:-godot}" --headless --main-pack "$scratch/case.pck" --quit-after 20
