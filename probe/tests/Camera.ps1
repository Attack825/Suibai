$ErrorActionPreference='Stop'
$PSNativeCommandUseErrorActionPreference=$true
$env:JAVA_HOME="D:\SDK\java_jdk\jdk17"
$env:Path="$env:JAVA_HOME\bin;D:\SDK\android_sdk\build-tools\35.0.0;$env:Path"
$api="D:\SDK\android_sdk\platforms\android-35\android.jar"
$work="$PSScriptRoot/../../.emu/camera13"
New-Item -ItemType Directory -Force "$work/assets" | Out-Null
Push-Location $work
try{
 Copy-Item "$PSScriptRoot/fixtures/test.pcm" assets/
 (Get-Content "$PSScriptRoot/AndroidManifest.xml" -Raw).Replace("dev.suibai.testvoice","dev.suibai.testcamera").Replace("P0Test","VoiceRun")|Set-Content AndroidManifest.xml
 javac -encoding UTF-8 --release 8 -cp "$api;../../probe/build/tmp/kotlin-classes/debug;D:\SDK\gradle\gradle-8.10\lib\kotlin-stdlib-1.9.24.jar" -d . ../../probe/tests/VoiceRun.java
 d8.bat --min-api 29 --lib $api --output . dev/suibai/probe/VoiceRun.class 'dev/suibai/probe/VoiceRun$FixtureApp.class'
 aapt2 link -I $api --manifest AndroidManifest.xml -A assets -o test.apk
 jar uf test.apk classes.dex
 apksigner.bat sign --ks ../../probe/probe.jks --ks-pass pass:android --out signed.apk test.apk
 $adb='D:\SDK\android_sdk\platform-tools\adb.exe'
 & $adb -s emulator-5582 install --no-incremental -r signed.apk
 & $adb -s emulator-5582 shell am instrument dev.suibai.testcamera/dev.suibai.probe.VoiceRun
}finally{Pop-Location}
