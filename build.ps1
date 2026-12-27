# Compila EcoLlamada en Windows sin Gradle y sin dependencias:
# solo JDK 17 + Android SDK (platform android-35 y build-tools).
# Uso:  powershell -ExecutionPolicy Bypass -File .\build.ps1
$ErrorActionPreference = "Stop"
Set-Location $PSScriptRoot

function Find-Tool($name, $javaHomeRelative) {
    if ($env:JAVA_HOME) {
        $candidate = Join-Path $env:JAVA_HOME $javaHomeRelative
        if (Test-Path $candidate) { return $candidate }
    }
    $cmd = Get-Command $name -ErrorAction SilentlyContinue
    if ($cmd) { return $cmd.Source }
    $studioJbr = "C:\Program Files\Android\Android Studio\jbr\bin\$name"
    if (Test-Path $studioJbr) { return $studioJbr }
    return $null
}

$javac = Find-Tool "javac.exe" "bin\javac.exe"
$jar = Find-Tool "jar.exe" "bin\jar.exe"
$keytool = Find-Tool "keytool.exe" "bin\keytool.exe"
if (-not $javac -or -not $jar -or -not $keytool) {
    throw "No se encontro un JDK 17. Instala Temurin 17 o Android Studio y define JAVA_HOME."
}

$sdk = $null
foreach ($candidate in @($env:ANDROID_HOME, $env:ANDROID_SDK_ROOT,
        (Join-Path $env:LOCALAPPDATA "Android\Sdk"))) {
    if ($candidate -and (Test-Path (Join-Path $candidate "platforms"))) {
        $sdk = $candidate; break
    }
}
if (-not $sdk) {
    throw "No se encontro el Android SDK. Define ANDROID_HOME. Necesitas platforms;android-35 y build-tools;35.0.0."
}

$platformJar = $null
foreach ($api in 35, 34, 33) {
    $candidate = Join-Path $sdk "platforms\android-$api\android.jar"
    if (Test-Path $candidate) { $platformJar = $candidate; break }
}
if (-not $platformJar) { throw "Falta platforms;android-35 en $sdk" }

$buildToolsDir = Get-ChildItem (Join-Path $sdk "build-tools") -Directory |
    Sort-Object Name | Select-Object -Last 1
if (-not $buildToolsDir) { throw "Faltan build-tools en $sdk" }
$bt = $buildToolsDir.FullName

$env:PATH = (Split-Path $javac) + ";" + $env:PATH

Write-Host "JDK:        $javac"
Write-Host "Android:    $platformJar"
Write-Host "BuildTools: $bt"

if (Test-Path "build") { Remove-Item "build" -Recurse -Force }
New-Item -ItemType Directory -Force "build\gen", "build\classes", "build\dex", "dist" | Out-Null

Write-Host "[1/6] Compilando recursos..."
& "$bt\aapt2.exe" compile --dir res -o build\res.zip
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile fallo" }

Write-Host "[2/6] Enlazando manifiesto y recursos..."
& "$bt\aapt2.exe" link -o build\ecollamada-unsigned.apk -I $platformJar `
    --manifest AndroidManifest.xml --java build\gen `
    --min-sdk-version 31 --target-sdk-version 35 `
    --version-code 5 --version-name 1.1.2 build\res.zip
if ($LASTEXITCODE -ne 0) { throw "aapt2 link fallo" }

Write-Host "[3/6] Compilando Java (sin dependencias externas)..."
$sources = Get-ChildItem -Recurse -Path src, build\gen -Filter *.java |
    ForEach-Object { $_.FullName }
& $javac -encoding UTF-8 -source 8 -target 8 -bootclasspath $platformJar `
    -d build\classes $sources
if ($LASTEXITCODE -ne 0) { throw "javac fallo" }

Write-Host "[4/6] Generando DEX..."
$classes = Get-ChildItem -Recurse -Path build\classes -Filter *.class |
    ForEach-Object { $_.FullName }
& "$bt\d8.bat" --min-api 31 --lib $platformJar --output build\dex $classes
if ($LASTEXITCODE -ne 0) { throw "d8 fallo" }
& $jar uf build\ecollamada-unsigned.apk -C build\dex classes.dex
if ($LASTEXITCODE -ne 0) { throw "jar uf fallo" }

Write-Host "[5/6] Alineando..."
& "$bt\zipalign.exe" -f -p 4 build\ecollamada-unsigned.apk build\ecollamada-aligned.apk
if ($LASTEXITCODE -ne 0) { throw "zipalign fallo" }

Write-Host "[6/6] Firmando..."
$keystore = "ecollamada-dev.keystore"
if (-not $env:ECOLLAMADA_KEYSTORE_PASSWORD) {
    throw "Define ECOLLAMADA_KEYSTORE_PASSWORD con la contraseña de tu clave local."
}
if (-not (Test-Path $keystore)) {
    Write-Host "Creando clave de firma local ($keystore). Guardala: sin ella no podras"
    Write-Host "actualizar la app sin desinstalarla (y perder las grabaciones internas)."
    & $keytool -genkeypair -keystore $keystore -alias ecollamada `
        -keyalg RSA -keysize 2048 -validity 10000 `
        -storepass $env:ECOLLAMADA_KEYSTORE_PASSWORD -keypass $env:ECOLLAMADA_KEYSTORE_PASSWORD `
        -dname "CN=EcoLlamada, O=DashGaming, C=ES"
    if ($LASTEXITCODE -ne 0) { throw "keytool fallo" }
}
& "$bt\apksigner.bat" sign --ks $keystore --ks-key-alias ecollamada `
    --ks-pass "pass:$env:ECOLLAMADA_KEYSTORE_PASSWORD" --key-pass "pass:$env:ECOLLAMADA_KEYSTORE_PASSWORD" `
    --out dist\EcoLlamada-1.1.2.apk build\ecollamada-aligned.apk
if ($LASTEXITCODE -ne 0) { throw "apksigner sign fallo" }
& "$bt\apksigner.bat" verify --verbose dist\EcoLlamada-1.1.2.apk | Select-Object -First 5

Write-Host ""
Write-Host "APK listo: dist\EcoLlamada-1.1.2.apk"
Get-FileHash dist\EcoLlamada-1.1.2.apk -Algorithm SHA256
Get-Item dist\EcoLlamada-1.1.2.apk | Format-List Name, Length, FullName
