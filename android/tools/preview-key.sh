#!/usr/bin/env bash
# Test-channel signing key (PKCS#12, alias nastolki-preview).
#   preview-key.sh create <file> — new key protected by $ANDROID_KEYSTORE_PASSWORD (only if <file> is absent)
#   preview-key.sh cert <file>   — SHA-256 of the signing certificate, lower-case hex, no colons
# The password never appears on the command line or in the log: keytool reads it from the environment.
set -euo pipefail
cmd="${1:?create|cert}"; file="${2:?keystore path}"
: "${ANDROID_KEYSTORE_PASSWORD:?ANDROID_KEYSTORE_PASSWORD is not set}"
case "$cmd" in
  create)
    [ ! -e "$file" ] || { echo "Key already exists: $file" >&2; exit 1; }
    [ "${#ANDROID_KEYSTORE_PASSWORD}" -ge 20 ] || { echo "Password must be at least 20 characters" >&2; exit 1; }
    keytool -genkeypair -storetype PKCS12 -keystore "$file" -alias nastolki-preview \
      -keyalg RSA -keysize 4096 -sigalg SHA256withRSA -validity 36500 \
      -dname "CN=Nastolki Preview, O=Nastolki" \
      -storepass:env ANDROID_KEYSTORE_PASSWORD -keypass:env ANDROID_KEYSTORE_PASSWORD -noprompt >/dev/null
    ;;
  cert)
    keytool -exportcert -storetype PKCS12 -keystore "$file" -alias nastolki-preview \
      -storepass:env ANDROID_KEYSTORE_PASSWORD | sha256sum | cut -d' ' -f1
    ;;
  *) echo "Unknown command: $cmd" >&2; exit 1 ;;
esac
