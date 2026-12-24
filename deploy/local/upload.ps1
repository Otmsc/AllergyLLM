# 用药安全平台本地 -> 云服务器上传脚本（pwsh 7）
# 前提：本地已完成 backend mvn package 与 frontend npm run build（VITE_BASE=/yaoanjian/ VITE_API_BASE=/yaoanjian/api）
# 用法：pwsh -File deploy/local/upload.ps1 [-Server xiaomi-server] [-Version 0.8.0]
# 注意：不上传 .env（密钥只在服务器端生成）；不上传任何用户数据
param(
    [string]$Server = "xiaomi-server",
    [string]$Version = "0.8.0"
)
$ErrorActionPreference = "Stop"
$repo = Split-Path -Parent (Split-Path -Parent $PSScriptRoot)
Set-Location $repo

$jar = "backend/target/allergy-platform-$Version.jar"
if (-not (Test-Path $jar)) { throw "missing $jar; run mvn package first" }
if (-not (Test-Path "frontend/dist/index.html")) { throw "missing frontend/dist; run npm run build first" }
if (-not (Select-String -Path "frontend/dist/index.html" -Pattern 'src="/yaoanjian/assets/' -Quiet)) {
    throw "dist was not built with VITE_BASE=/yaoanjian/ (quote-anchored check; DEC-079 MSYS env mangling guard)"
}

$remote = "${Server}:/opt/yaoanjian"
ssh $Server "mkdir -p /opt/yaoanjian/{backend/target,frontend/dist,init,migrations,seed,scripts,nginx,backups,logs}"
# 清理旧构建产物：残留多版本 jar 会让通配符 COPY 选错文件；dist 旧哈希资源无引用但占磁盘（DEC-052）
ssh $Server "rm -f /opt/yaoanjian/backend/target/allergy-platform-*.jar && rm -rf /opt/yaoanjian/frontend/dist && mkdir -p /opt/yaoanjian/frontend/dist"

scp "$jar" "$remote/backend/target/"
scp deploy/backend/Dockerfile "$remote/backend/"
scp deploy/frontend/Dockerfile deploy/frontend/nginx.conf deploy/frontend/security-headers.conf "$remote/frontend/"
scp -r frontend/dist/* "$remote/frontend/dist/"
scp deploy/docker-compose.prod.yml deploy/.env.example "$remote/"
scp deploy/init/* "$remote/init/"
scp deploy/migrations/* "$remote/migrations/"
scp deploy/seed/knowledge_data.sql.gz "$remote/seed/"
scp deploy/scripts/*.sh "$remote/scripts/"
scp deploy/nginx/host-yaoanjian.conf "$remote/nginx/"

# 统一 LF 与可执行权限
ssh $Server "cd /opt/yaoanjian && find init scripts -name '*.sh' -exec sed -i 's/\r`$//' {} + && chmod +x scripts/*.sh init/*.sh"
# BUG-049: Windows scp 保留本地权限，dist/assets 可能为 700，容器 nginx 非 root 读不到 -> 403 白屏
ssh $Server "chmod -R a+rX /opt/yaoanjian/frontend/dist"
Write-Host "upload complete -> $remote (version $Version)"
