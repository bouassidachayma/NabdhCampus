#!/usr/bin/env bash
# Regenerates the DEMO TLS material of the operator room (self-signed certificate, 5 years).
# server/.../nabdh-keystore.p12   = private key + certificate (server only)
# client-core/.../nabdh-truststore.p12 = certificate only (what clients trust)
# The password is a demo value: never reuse this setup in production.
set -e
PASS="${1:-nabdh-demo}"
cd "$(dirname "$0")/.."
rm -f server/src/main/resources/nabdh-keystore.p12 client-core/src/main/resources/nabdh-truststore.p12
keytool -J-Dkeystore.pkcs12.legacy -genkeypair -alias nabdh-operator -keyalg RSA -keysize 2048 -sigalg SHA256withRSA -validity 1825 \
  -dname "CN=localhost, OU=Nabdh Campus, O=FSS Sfax, C=TN" -ext "SAN=dns:localhost,ip:127.0.0.1" \
  -storetype PKCS12 -keystore server/src/main/resources/nabdh-keystore.p12 -storepass "$PASS" -keypass "$PASS"
keytool -J-Dkeystore.pkcs12.legacy -exportcert -alias nabdh-operator -keystore server/src/main/resources/nabdh-keystore.p12 \
  -storepass "$PASS" -rfc -file nabdh.cer
keytool -J-Dkeystore.pkcs12.legacy -importcert -noprompt -alias nabdh-operator -file nabdh.cer -storetype PKCS12 \
  -keystore client-core/src/main/resources/nabdh-truststore.p12 -storepass "$PASS"
rm -f nabdh.cer
echo "Keystore and truststore regenerated (password: $PASS)."
