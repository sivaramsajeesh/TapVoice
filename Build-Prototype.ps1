param(
 [string]$Jdk=$env:JAVA_HOME,
 [string]$Sdk=$env:ANDROID_HOME,
 [string]$BuildTools="$Sdk\build-tools\35.0.0",
 [string]$Platform="$Sdk\platforms\android-35\android.jar"
)
$ErrorActionPreference="Stop"
Push-Location $PSScriptRoot
try {
$env:JAVA_HOME=(Resolve-Path $Jdk).Path
$env:Path="$env:JAVA_HOME\bin;"+$env:Path
$bt=(Resolve-Path $BuildTools).Path
$api=(Resolve-Path $Platform).Path
$src="app/src/main"
$build="build/manual-"+[guid]::NewGuid().ToString("N")
New-Item -ItemType Directory -Force "$build/classes","$build/dex" | Out-Null
$qr="build/core-3.5.3.jar"
if(!(Test-Path $qr)){Invoke-WebRequest -UseBasicParsing -Uri "https://repo.maven.apache.org/maven2/com/google/zxing/core/3.5.3/core-3.5.3.jar" -OutFile $qr}
if((Get-FileHash $qr -Algorithm SHA256).Hash -ne "8D8064C1636FDAEF7189DD9055C7D59950A8940A12F2293956446EC3C109FD82"){throw "Incorrect ZXing core checksum"}
function Confirm-ToolExit { if($LASTEXITCODE -ne 0){ throw "Build step failed with $LASTEXITCODE" } }
$files=(Get-ChildItem "$src/java" -Recurse -Filter *.java).FullName
javac -classpath $qr -encoding UTF-8 -source 8 -target 8 -bootclasspath "$api;$bt/core-lambda-stubs.jar" -d "$build/classes" $files
Confirm-ToolExit
jar cf "$build/app.jar" -C "$build/classes" .
Confirm-ToolExit
& "$bt/aapt2.exe" compile --dir "$src/res" -o "$build/res.zip"
Confirm-ToolExit
(Get-Content -Raw "$src/AndroidManifest.xml").Replace('<manifest xmlns:', '<manifest package="in.tapvoice.app" android:versionCode="13" android:versionName="2.1-rc4" xmlns:') | Set-Content -Encoding utf8 "$build/AndroidManifest.xml"
& "$bt/aapt2.exe" link -I $api --manifest "$build/AndroidManifest.xml" --min-sdk-version 26 --target-sdk-version 35 -o "$build/tmp.apk" "$build/res.zip"
Confirm-ToolExit
java -cp "$bt/lib/d8.jar" com.android.tools.r8.D8 --lib $api --min-api 26 --output "$build/dex" "$build/app.jar" $qr
Confirm-ToolExit
$aar="build/llama-android-0.1.1.aar"
if(!(Test-Path $aar)){Invoke-WebRequest -UseBasicParsing -Uri "https://repo.maven.apache.org/maven2/dev/ffmpegkit-maintained/llama-android/0.1.1/llama-android-0.1.1.aar" -OutFile $aar}
if((Get-FileHash $aar).Hash -ne "FDCCF04C77DE470004D7E54679BB918074EE9DBF31EA75AF8C014D19C31E7501"){throw "Wrong runtime hash"}
New-Item -ItemType Directory -Force "$build/native/lib" | Out-Null
tar.exe -xf $aar -C "$build/native/lib" --strip-components 1 jni/arm64-v8a
Confirm-ToolExit
if(!(Test-Path "$build/native/lib/arm64-v8a/libllama_jni.so")){throw "Missing ARM64 inference engine"}
jar uf "$build/tmp.apk" -C "$build/dex" classes.dex -C "$build/native" lib
Confirm-ToolExit
& "$bt/zipalign.exe" -f -p 4 "$build/tmp.apk" "$build/aligned.apk"
Confirm-ToolExit
if (!(Test-Path build/dev.jks)){keytool -genkeypair -keystore build/dev.jks -keyalg RSA -keysize 2048 -validity 3650 -alias tapvoice -storepass android -keypass android -dname "CN=TapVoice Prototype,O=Android Development";Confirm-ToolExit}
java -jar "$bt/lib/apksigner.jar" sign --ks build/dev.jks --ks-pass pass:android --key-pass pass:android --v4-signing-enabled false --out build/TapVoice.apk "$build/aligned.apk"
Confirm-ToolExit
java -jar "$bt/lib/apksigner.jar" verify --verbose build/TapVoice.apk
Confirm-ToolExit
& "$bt/aapt.exe" dump badging build/TapVoice.apk | Select-Object -First 14



} finally { Pop-Location }
