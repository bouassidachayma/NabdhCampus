@echo off
rem Regenerates the DEMO TLS material of the operator room. Run from the project root: scripts\generate-keystores.bat
set PASS=nabdh-demo
del /q server\src\main\resources\nabdh-keystore.p12 client-core\src\main\resources\nabdh-truststore.p12 2>nul
keytool -J-Dkeystore.pkcs12.legacy -genkeypair -alias nabdh-operator -keyalg RSA -keysize 2048 -sigalg SHA256withRSA -validity 1825 -dname "CN=localhost, OU=Nabdh Campus, O=FSS Sfax, C=TN" -ext "SAN=dns:localhost,ip:127.0.0.1" -storetype PKCS12 -keystore server\src\main\resources\nabdh-keystore.p12 -storepass %PASS% -keypass %PASS%
keytool -J-Dkeystore.pkcs12.legacy -exportcert -alias nabdh-operator -keystore server\src\main\resources\nabdh-keystore.p12 -storepass %PASS% -rfc -file nabdh.cer
keytool -J-Dkeystore.pkcs12.legacy -importcert -noprompt -alias nabdh-operator -file nabdh.cer -storetype PKCS12 -keystore client-core\src\main\resources\nabdh-truststore.p12 -storepass %PASS%
del nabdh.cer
echo Keystore and truststore regenerated (password: %PASS%).
