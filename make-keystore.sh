#!/usr/bin/env bash
# Creates your permanent release key. Run ONCE, then keep soundbeat-release.jks + the passwords safe forever:
# every future update of the app (on Myket too) must be signed with this same file.
set -euo pipefail
keytool -genkeypair -v -keystore soundbeat-release.jks -alias soundbeat -keyalg RSA -keysize 2048 -validity 10000
echo
echo "Done: soundbeat-release.jks"
echo "For GitHub: base64 -w0 soundbeat-release.jks   (paste the output into the SB_KEYSTORE_B64 secret)"
