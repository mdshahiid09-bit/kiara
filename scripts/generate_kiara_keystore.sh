#!/usr/bin/env bash
set -euo pipefail

KEYSTORE_OUT="${HOME}/kiara-release.jks"
ALIAS="kiara_release"

if [ -f "$KEYSTORE_OUT" ]; then
  echo "Permanent keystore already exists at $KEYSTORE_OUT — refusing to overwrite."
  exit 1
fi

echo "Generating permanent KIARA Android release keystore at: $KEYSTORE_OUT"
echo "You will be prompted to choose a strong password. NEVER commit this file or password to GitHub."
keytool -genkeypair -v   -keystore "$KEYSTORE_OUT"   -alias "$ALIAS"   -keyalg RSA   -keysize 4096   -validity 10000

echo ""
echo "Recording SHA-256 Signing Fingerprint:"
keytool -list -v -keystore "$KEYSTORE_OUT" -alias "$ALIAS" | grep "SHA256:"

echo ""
echo "To upload to GitHub Actions Secret KIARA_KEYSTORE_BASE64, run:"
echo "  base64 -w 0 "$KEYSTORE_OUT" | gh secret set KIARA_KEYSTORE_BASE64 -R mdshahiid09-bit/kiara"
