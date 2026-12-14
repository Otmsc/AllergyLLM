# 开发环境就绪自检（BUG-047）：登录报「无法连接服务器」时先跑本脚本定位是哪一端没起来。
# 用法：powershell -File scripts/check_dev_ready.ps1
$ErrorActionPreference = 'Continue'

function Test-Port([int]$Port) {
  $c = Get-NetTCPConnection -LocalPort $Port -State Listen -ErrorAction SilentlyContinue
  if ($c) {
    $p = Get-CimInstance Win32_Process -Filter "ProcessId=$($c[0].OwningProcess)"
    Write-Host "  监听中 PID=$($p.ProcessId) ($($p.Name))"
    return $true
  }
  Write-Host "  无监听"
  return $false
}

Write-Host "[1/3] 后端 8080（IDE AllergyApplication 运行配置）"
$backendUp = Test-Port 8080
if ($backendUp) {
  try {
    $r = Invoke-WebRequest -Uri 'http://127.0.0.1:8080/actuator/health' -UseBasicParsing -TimeoutSec 5
    Write-Host "  健康检查: $($r.StatusCode)（UP 即就绪）"
  } catch {
    Write-Host "  端口在监听但健康检查失败（可能仍在启动中）: $($_.Exception.Message)"
    $backendUp = $false
  }
}

Write-Host "[2/3] 前端 5173（VSCode npm run dev）"
$frontendUp = Test-Port 5173

Write-Host "[3/3] 经前端代理的登录接口"
if ($frontendUp) {
  try {
    $r2 = Invoke-WebRequest -Uri 'http://127.0.0.1:5173/api/auth/login' -Method POST -ContentType 'application/json' `
      -Body '{"username":"user","password":"123456"}' -UseBasicParsing -TimeoutSec 8
    Write-Host "  代理登录: $($r2.StatusCode)（链路正常）"
  } catch {
    Write-Host "  代理登录失败: $($_.Exception.Message)"
  }
}

Write-Host ''
if ($backendUp -and $frontendUp) {
  Write-Host '结论: 前后端均就绪，可访问 http://localhost:5173/'
} elseif (-not $backendUp) {
  Write-Host '结论: 后端未就绪。请在 IDE 启动 AllergyApplication 运行配置并等待启动完成（约 10-30 秒）；改过后端代码需先 Rebuild。'
} else {
  Write-Host '结论: 前端未就绪。请在 frontend 目录执行 npm run dev。'
}
