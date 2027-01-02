# 构建安卓演示包（DEC-105）
# 用法（在仓库根目录）：
#   pwsh scripts/build-android.ps1
# 依赖：JDK 17、Android SDK（platforms;android-34 / build-tools;34.0.0 / platform-tools）
# 产物：frontend/android/app/build/outputs/apk/debug/app-debug.apk → 复制为 frontend/public/download/yaoanjian-demo.apk

param(
  [string]$ApiBase = 'https://101.37.241.65/yaoanjian/api',
  [string]$JdkHome = 'C:\Users\tom\.jdks\ms-17.0.19',
  [string]$SdkHome = 'C:\Users\tom\Android\Sdk'
)

$ErrorActionPreference = 'Stop'
$frontend = Join-Path (Split-Path -Parent $PSScriptRoot) 'frontend'
if (-not (Test-Path $frontend)) { throw "未找到 frontend 目录：$frontend" }

$env:JAVA_HOME = $JdkHome
$env:ANDROID_HOME = $SdkHome
$env:ANDROID_SDK_ROOT = $SdkHome

Push-Location $frontend
try {
  # 1) 安卓版 Web 产物：根路径（本地 https://localhost 加载）+ 绝对 API 地址
  # 构建前暂移 public/download（内含上一版 APK），避免把安装包嵌套打进 APK 资源
  $downloadDir = Join-Path $frontend 'public\download'
  $downloadBak = Join-Path $frontend '.download-bak'
  $hasDownload = Test-Path $downloadDir
  if ($hasDownload) { Move-Item $downloadDir $downloadBak -Force }
  $env:VITE_BASE = '/'
  $env:VITE_API_BASE = $ApiBase
  npx vite build --outDir dist-android
  $buildCode = $LASTEXITCODE
  if ($hasDownload) { Move-Item $downloadBak $downloadDir -Force }
  if ($buildCode -ne 0) { throw 'vite build 失败' }

  # 2) 同步 Web 产物与 Capacitor 插件到 android 工程
  npx cap sync android
  if ($LASTEXITCODE -ne 0) { throw 'cap sync 失败' }

  # 3) 构建 debug APK（演示包：放行服务器自签证书，仅验收演示）
  Push-Location (Join-Path $frontend 'android')
  try {
    .\gradlew.bat assembleDebug --no-daemon
    if ($LASTEXITCODE -ne 0) { throw 'gradle assembleDebug 失败' }
  } finally {
    Pop-Location
  }

  # 4) 复制为站点可下载文件
  $apk = Join-Path $frontend 'android\app\build\outputs\apk\debug\app-debug.apk'
  $targetDir = Join-Path $frontend 'public\download'
  New-Item -ItemType Directory -Force -Path $targetDir | Out-Null
  Copy-Item $apk (Join-Path $targetDir 'yaoanjian-demo.apk') -Force
  Write-Host "APK 已生成：$(Join-Path $targetDir 'yaoanjian-demo.apk')"
} finally {
  Pop-Location
}
