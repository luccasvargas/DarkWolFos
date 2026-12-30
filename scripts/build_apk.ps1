$ErrorActionPreference = "Stop"

$root      = "C:\Users\lucca\.gemini\antigravity\scratch\dark-wolf-os"
$appDir    = "$root\app"
$buildDir  = "$root\build"
$distDir   = "$root\dist"
$sdk       = "$env:LOCALAPPDATA\Android\Sdk"
$bt        = "$sdk\build-tools\35.0.0"
$androidJar = "$sdk\platforms\android-35\android.jar"

$aapt2     = "$bt\aapt2.exe"
$aapt      = "$bt\aapt.exe"
$d8        = "$bt\d8.bat"
$zipalign  = "$bt\zipalign.exe"
$apksigner = "$bt\apksigner.bat"

if (Test-Path $buildDir) { Remove-Item -Recurse -Force $buildDir }
New-Item -ItemType Directory -Force -Path "$buildDir\res_flat", "$buildDir\gen", "$buildDir\classes", "$buildDir\dex", $distDir | Out-Null

Write-Host "[1/5] Compiling resources with aapt2..."
& $aapt2 compile --dir "$appDir\res" -o "$buildDir\res_flat\resources.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 compile failed" }

& $aapt2 link `
    -I $androidJar `
    --manifest "$appDir\AndroidManifest.xml" `
    --java "$buildDir\gen" `
    -o "$buildDir\base.apk" `
    "$buildDir\res_flat\resources.zip"
if ($LASTEXITCODE -ne 0) { throw "aapt2 link failed" }

Write-Host "[2/5] Compiling Java sources (target Java 8 for Android 7.1.2+)..."
$javaFiles = @(Get-ChildItem -Recurse -Path "$appDir\src", "$buildDir\gen" -Filter "*.java" | Select-Object -ExpandProperty FullName)
& javac -source 8 -target 8 -encoding UTF-8 -bootclasspath $androidJar -d "$buildDir\classes" $javaFiles
if ($LASTEXITCODE -ne 0) { throw "javac failed" }

Write-Host "[3/5] Converting bytecode to DEX with d8 (min-api 24)..."
& jar cf "$buildDir\classes.jar" -C "$buildDir\classes" .
if ($LASTEXITCODE -ne 0) { throw "jar failed" }
& cmd /c "`"$d8`" --min-api 24 --lib `"$androidJar`" --output `"$buildDir\dex`" `"$buildDir\classes.jar`""
if ($LASTEXITCODE -ne 0) { throw "d8 failed" }

Write-Host "[4/5] Packaging classes.dex and aligning APK..."
Copy-Item "$buildDir\base.apk" "$buildDir\unsigned.apk" -Force
python -c "import zipfile; z=zipfile.ZipFile(r'$buildDir\unsigned.apk','a',zipfile.ZIP_DEFLATED); z.write(r'$buildDir\dex\classes.dex','classes.dex'); z.close()"
if ($LASTEXITCODE -ne 0) { throw "zip classes.dex failed" }

& $zipalign -f -p 4 "$buildDir\unsigned.apk" "$buildDir\aligned.apk"
if ($LASTEXITCODE -ne 0) { throw "zipalign failed" }

Write-Host "[5/5] Signing APK (v1 + v2 for Android 7.1.2 and Android 9)..."
$ks = "$root\darkwolf.keystore"
if (-not (Test-Path $ks)) {
    & keytool -genkeypair -v -keystore $ks -alias darkwolf -keyalg RSA -keysize 2048 -validity 10000 `
        -storepass darkwolf2026 -keypass darkwolf2026 `
        -dname "CN=Dark Wolf OS, OU=TV, O=DarkWolf, L=BR, ST=SP, C=BR"
    if ($LASTEXITCODE -ne 0) { throw "keytool failed" }
}

$finalApk = "$distDir\DarkWolFos.apk"
& cmd /c "`"$apksigner`" sign --ks `"$ks`" --ks-key-alias darkwolf --ks-pass pass:darkwolf2026 --key-pass pass:darkwolf2026 --min-sdk-version 21 --v1-signing-enabled true --v2-signing-enabled true --out `"$finalApk`" `"$buildDir\aligned.apk`""
if ($LASTEXITCODE -ne 0) { throw "apksigner sign failed" }

Write-Host "`n=== VERIFYING APK ==="
& cmd /c "`"$apksigner`" verify --verbose `"$finalApk`""
if ($LASTEXITCODE -ne 0) { throw "apksigner verify failed" }

& $aapt dump badging "$finalApk" | Select-String "package:|sdkVersion|targetSdkVersion|application-label|leanback|launchable-activity"
Get-Item $finalApk | Select-Object Name, Length
