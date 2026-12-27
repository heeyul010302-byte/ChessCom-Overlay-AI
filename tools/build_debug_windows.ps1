$ErrorActionPreference = "Stop"
$ProjectRoot = Split-Path -Parent (Split-Path -Parent $MyInvocation.MyCommand.Path)
Set-Location $ProjectRoot

Write-Host "[1/3] Android SDK / Gradle 확인"
if (-not $env:ANDROID_HOME -and -not $env:ANDROID_SDK_ROOT) {
    Write-Error "ANDROID_HOME 또는 ANDROID_SDK_ROOT가 설정되어 있지 않습니다. Android Studio에서 Android SDK 35와 NDK를 설치한 뒤 환경 변수를 설정하세요."
}
if (-not (Get-Command gradle -ErrorAction SilentlyContinue)) {
    Write-Error "Gradle 실행 파일을 찾지 못했습니다. Android Studio에서 이 프로젝트를 열어 Gradle Sync 후 Build > Build APK(s)를 선택하거나, Gradle 8.9를 설치해 gradle :app:assembleDebug를 실행하세요."
}

Write-Host "[2/3] Stockfish ARM64 실행 파일 확인"
$Engine = Join-Path $ProjectRoot "app/src/main/jniLibs/arm64-v8a/libstockfish.so"
if (-not (Test-Path $Engine)) {
    Write-Host "Stockfish 바이너리가 없습니다. MSYS2/Git Bash에서 다음 작업을 먼저 완료하세요:"
    Write-Host '  $env:ANDROID_NDK_HOME="C:/Users/<you>/AppData/Local/Android/Sdk/ndk/<NDK_VERSION>"'
    Write-Host '  bash tools/build_stockfish_arm64.sh'
    Write-Error "Stockfish가 생성되지 않아 완전한 APK를 빌드할 수 없습니다."
}

Write-Host "[3/3] Debug APK 빌드"
gradle --no-daemon :app:assembleDebug
$Apk = Join-Path $ProjectRoot "app/build/outputs/apk/debug/app-debug.apk"
if (-not (Test-Path $Apk)) { throw "빌드 명령은 끝났지만 APK 파일을 찾지 못했습니다: $Apk" }
Write-Host "APK 생성 완료: $Apk"
