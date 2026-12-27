#!/usr/bin/env bash
# Compila EcoLlamada sin Gradle y sin dependencias: solo JDK 17 + Android SDK
# (platform android-35 y build-tools). Genera dist/EcoLlamada-1.1.2.apk
set -euo pipefail
cd "$(dirname "$0")"

# --- Localizar JDK ---
if [ -n "${JAVA_HOME:-}" ] && [ -x "$JAVA_HOME/bin/javac" ]; then
  JAVAC="$JAVA_HOME/bin/javac"; JAR="$JAVA_HOME/bin/jar"; KEYTOOL="$JAVA_HOME/bin/keytool"
elif command -v javac >/dev/null 2>&1; then
  JAVAC="$(command -v javac)"; JAR="$(command -v jar)"; KEYTOOL="$(command -v keytool)"
else
  echo "ERROR: no se encontró un JDK 17. Define JAVA_HOME o instala Temurin 17." >&2
  exit 1
fi

# --- Localizar Android SDK ---
SDK=""
for candidate in "${ANDROID_HOME:-}" "${ANDROID_SDK_ROOT:-}" \
    "$HOME/Android/Sdk" "$HOME/Library/Android/sdk" "/opt/android-sdk"; do
  if [ -n "$candidate" ] && [ -d "$candidate/platforms" ]; then SDK="$candidate"; break; fi
done
if [ -z "$SDK" ]; then
  echo "ERROR: no se encontró el Android SDK. Define ANDROID_HOME." >&2
  echo "Necesitas: platforms;android-35 y build-tools;35.0.0 (con sdkmanager)." >&2
  exit 1
fi

PLATFORM_JAR=""
for api in 35 34 33; do
  if [ -f "$SDK/platforms/android-$api/android.jar" ]; then
    PLATFORM_JAR="$SDK/platforms/android-$api/android.jar"; break
  fi
done
if [ -z "$PLATFORM_JAR" ]; then
  echo "ERROR: falta platforms;android-35 en $SDK" >&2; exit 1
fi

BUILD_TOOLS="$(ls -d "$SDK"/build-tools/*/ 2>/dev/null | sort -V | tail -n 1)"
if [ -z "$BUILD_TOOLS" ] || [ ! -x "${BUILD_TOOLS}aapt2" ]; then
  echo "ERROR: faltan build-tools en $SDK" >&2; exit 1
fi

export PATH="$(dirname "$JAVAC"):$PATH"

echo "JDK:        $JAVAC"
echo "Android:    $PLATFORM_JAR"
echo "BuildTools: $BUILD_TOOLS"

rm -rf build
mkdir -p build/gen build/classes build/dex dist

echo "[1/6] Compilando recursos..."
"${BUILD_TOOLS}aapt2" compile --dir res -o build/res.zip

echo "[2/6] Enlazando manifiesto y recursos..."
"${BUILD_TOOLS}aapt2" link \
  -o build/ecollamada-unsigned.apk \
  -I "$PLATFORM_JAR" \
  --manifest AndroidManifest.xml \
  --java build/gen \
  --min-sdk-version 31 \
  --target-sdk-version 35 \
  --version-code 5 \
  --version-name 1.1.2 \
  build/res.zip

echo "[3/6] Compilando Java (sin dependencias externas)..."
find src build/gen -name '*.java' > build/sources.txt
"$JAVAC" -encoding UTF-8 -source 8 -target 8 \
  -bootclasspath "$PLATFORM_JAR" \
  -d build/classes @build/sources.txt

echo "[4/6] Generando DEX..."
find build/classes -name '*.class' > build/classes.txt
"${BUILD_TOOLS}d8" --min-api 31 --lib "$PLATFORM_JAR" \
  --output build/dex @build/classes.txt
"$JAR" uf build/ecollamada-unsigned.apk -C build/dex classes.dex

echo "[5/6] Alineando..."
"${BUILD_TOOLS}zipalign" -f -p 4 build/ecollamada-unsigned.apk build/ecollamada-aligned.apk

echo "[6/6] Firmando..."
KEYSTORE="ecollamada-dev.keystore"
if [ -z "${ECOLLAMADA_KEYSTORE_PASSWORD:-}" ]; then
  echo "Define ECOLLAMADA_KEYSTORE_PASSWORD con la contraseña de tu clave local." >&2
  exit 1
fi
if [ ! -f "$KEYSTORE" ]; then
  echo "Creando clave de firma local ($KEYSTORE). Guárdala: sin ella no podrás"
  echo "actualizar la app sin desinstalarla (y perder las grabaciones internas)."
  "$KEYTOOL" -genkeypair -keystore "$KEYSTORE" -alias ecollamada \
    -keyalg RSA -keysize 2048 -validity 10000 \
    -storepass "$ECOLLAMADA_KEYSTORE_PASSWORD" -keypass "$ECOLLAMADA_KEYSTORE_PASSWORD" \
    -dname "CN=EcoLlamada, O=DashGaming, C=ES"
fi
"${BUILD_TOOLS}apksigner" sign \
  --ks "$KEYSTORE" --ks-key-alias ecollamada \
  --ks-pass "pass:$ECOLLAMADA_KEYSTORE_PASSWORD" --key-pass "pass:$ECOLLAMADA_KEYSTORE_PASSWORD" \
  --out dist/EcoLlamada-1.1.2.apk build/ecollamada-aligned.apk
"${BUILD_TOOLS}apksigner" verify --verbose dist/EcoLlamada-1.1.2.apk | head -n 5

echo
echo "APK listo: dist/EcoLlamada-1.1.2.apk"
if command -v sha256sum >/dev/null 2>&1; then sha256sum dist/EcoLlamada-1.1.2.apk; fi
ls -lh dist/EcoLlamada-1.1.2.apk
