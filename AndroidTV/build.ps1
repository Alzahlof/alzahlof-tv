$ErrorActionPreference = "Stop"
$appRoot = Split-Path -Parent $MyInvocation.MyCommand.Path
$outRoot = Split-Path -Parent $appRoot
$sdkRoot = $env:ANDROID_HOME
if (-not $sdkRoot) { $sdkRoot = "$env:LOCALAPPDATA\Android\Sdk" }
$platform = Join-Path $sdkRoot "platforms\android-37.0"
$tools = Join-Path $sdkRoot "build-tools\36.0.0"
$workRoot = Join-Path (Split-Path -Parent (Split-Path -Parent $outRoot)) "work\PrayerDisplayBuild"
New-Item -ItemType Directory -Force $workRoot | Out-Null
$generated = Join-Path $workRoot "generated"
$dexDir = Join-Path $workRoot "dex"
New-Item -ItemType Directory -Force $generated,$dexDir | Out-Null
$androidJar = Join-Path $platform "android.jar"
$aapt2 = Join-Path $tools "aapt2.exe"
$javac = (Get-Command javac).Source
$d8 = Join-Path $tools "d8.bat"
$zipalign = Join-Path $tools "zipalign.exe"
$apksigner = Join-Path $tools "apksigner.bat"
$base = Join-Path $workRoot "unsigned.apk"
$aligned = Join-Path $workRoot "aligned.apk"
$compiledRes = Join-Path $workRoot "resources.zip"
$classes = Join-Path $workRoot "classes"
New-Item -ItemType Directory -Force $classes | Out-Null

& $aapt2 compile --dir (Join-Path $appRoot "res") -o $compiledRes
if ($LASTEXITCODE -ne 0) { throw "Android resource compilation failed." }
& $aapt2 link -o $base --manifest (Join-Path $appRoot "AndroidManifest.xml") -I $androidJar --min-sdk-version 23 --target-sdk-version 28 --version-code 2 --version-name 1.1 --java $generated -A (Join-Path $appRoot "assets") $compiledRes
if ($LASTEXITCODE -ne 0) { throw "Android package linking failed." }
$javaSources = Get-ChildItem (Join-Path $appRoot "src") -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }
& $javac -source 8 -target 8 -classpath $androidJar -d $classes $javaSources
if ($LASTEXITCODE -ne 0) { throw "Java compilation failed." }
$classFiles = Get-ChildItem $classes -Filter "*.class" -Recurse | ForEach-Object { $_.FullName }
& $d8 --min-api 23 --lib $androidJar --output $dexDir $classFiles
if ($LASTEXITCODE -ne 0) { throw "Android dex compilation failed." }
$dex = Join-Path $dexDir "classes.dex"
$baseArg = $base
$dexArg = $dex
& python -c "import sys,zipfile; a=zipfile.ZipFile(sys.argv[1],'a',zipfile.ZIP_DEFLATED); a.write(sys.argv[2],'classes.dex'); a.close()" $baseArg $dexArg
if ($LASTEXITCODE -ne 0) { throw "Adding app code to APK failed." }
& $zipalign -f 4 $base $aligned
if ($LASTEXITCODE -ne 0) { throw "APK alignment failed." }
$key = Join-Path $workRoot "tv-debug.keystore"
if (-not (Test-Path $key)) {
  & keytool -genkeypair -keystore $key -storepass android -keypass android -alias tvapp -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Prayer Display, O=Local Build, C=NZ"
  if ($LASTEXITCODE -ne 0) { throw "APK signing key creation failed." }
}
$apk = Join-Path $outRoot "PrayerDisplay-AndroidTV.apk"
& $apksigner sign --ks $key --ks-pass pass:android --key-pass pass:android --out $apk $aligned
if ($LASTEXITCODE -ne 0) { throw "APK signing failed." }
& $apksigner verify $apk
if ($LASTEXITCODE -ne 0) { throw "APK signature verification failed." }
Write-Host "Created $apk"
