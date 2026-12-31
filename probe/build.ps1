$ErrorActionPreference="Stop"
$PSNativeCommandUseErrorActionPreference=$true
$root=Split-Path -Parent $PSScriptRoot
Push-Location $root
try {
    if(!$env:ANDROID_HOME){$env:ANDROID_HOME="D:\SDK\android_sdk"}
    if(!$env:JAVA_HOME){$env:JAVA_HOME="D:\SDK\java_jdk\jdk17"}
    $gradle="D:\SDK\gradle\gradle-8.10\bin\gradle.bat"
    if(Test-Path $gradle){
        & $gradle -g .emu/gradleHome --max-workers=3 :probe:assembleDebug
    } else {
        .\gradlew.bat :probe:assembleDebug
    }
    if ($LASTEXITCODE -ne 0) { throw "Gradle build failed" }
    New-Item -ItemType Directory -Force artifacts/debug | Out-Null
    Copy-Item probe/build/outputs/apk/debug/probe-debug.apk artifacts/debug/Suibai.apk
} finally {Pop-Location}
