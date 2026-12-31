$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$env:JAVA_HOME="D:\SDK\java_jdk\jdk17"; $env:Path="$env:JAVA_HOME\bin;D:\SDK\android_sdk\build-tools\35.0.0;$env:Path"
$api="D:\SDK\android_sdk\platforms\android-35\android.jar"
New-Item -ItemType Directory -Force "$PSScriptRoot/../../.emu/asr6/assets","$PSScriptRoot/../../artifacts/tests" | Out-Null
Push-Location "$PSScriptRoot/../../.emu/asr6"
try {
Copy-Item "$PSScriptRoot/fixtures/*" assets/
Copy-Item "$PSScriptRoot/AndroidManifest.xml" .
javac -encoding UTF-8 --release 8 -cp "$api;../../probe/build/intermediates/javac/debug/compileDebugJavaWithJavac/classes;../../probe/classes.jar;D:\SDK\gradle\gradle-8.10\lib\kotlin-stdlib-1.9.24.jar" -d . ../../probe/tests/P0Test.java
d8.bat --min-api 29 --lib $api --output . dev/suibai/probe/P0Test.class
aapt2 link -I $api --manifest AndroidManifest.xml -A assets -o test.apk
jar uf test.apk classes.dex
apksigner.bat sign --ks ../../probe/probe.jks --ks-pass pass:android --out signed.apk test.apk
$adb='D:\SDK\android_sdk\platform-tools\adb.exe'
& $adb -s emulator-5582 install --no-incremental -r signed.apk
& $adb -s emulator-5582 shell am instrument -w dev.suibai.testvoice/dev.suibai.probe.P0Test | Tee-Object ../../artifacts/tests/results.txt
if (-not (Select-String -Path ../../artifacts/tests/results.txt -Quiet -Pattern "^INSTRUMENTATION_CODE: -1$")) {throw "P0 instrumentation failed"}


} finally { Pop-Location }
