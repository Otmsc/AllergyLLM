#!/bin/bash
# 用药安全平台服务器一次性初始化（Alibaba Cloud Linux 3，2C/1.8G）
# 内容：2GB swap、Docker CE + compose 插件（阿里云镜像源）、应用目录
# 幂等：重复执行安全；不触碰 MiShop / TCM / 宿主 nginx / 宿主 MySQL
set -euo pipefail

echo "== swap =="
if ! swapon --show | grep -q '/swapfile'; then
    fallocate -l 2G /swapfile
    chmod 600 /swapfile
    mkswap /swapfile
    swapon /swapfile
fi
grep -q '^/swapfile' /etc/fstab || echo '/swapfile none swap sw 0 0' >> /etc/fstab
sysctl -w vm.swappiness=10 >/dev/null
grep -q 'vm.swappiness' /etc/sysctl.conf || echo 'vm.swappiness=10' >> /etc/sysctl.conf

echo "== docker install =="
if ! command -v docker >/dev/null; then
    dnf -y install dnf-plugins-core
    dnf config-manager --add-repo https://mirrors.aliyun.com/docker-ce/linux/centos/docker-ce.repo
    sed -i 's/\$releasever/8/g' /etc/yum.repos.d/docker-ce.repo
    dnf -y install docker-ce docker-ce-cli containerd.io docker-compose-plugin
fi

mkdir -p /etc/docker
if [ ! -f /etc/docker/daemon.json ]; then
    cat > /etc/docker/daemon.json <<'EOF'
{
  "registry-mirrors": ["https://docker.m.daocloud.io", "https://docker.1ms.run"],
  "log-driver": "json-file",
  "log-opts": { "max-size": "10m", "max-file": "3" }
}
EOF
fi
systemctl enable --now docker

echo "== app dirs =="
mkdir -p /opt/yaoanjian/{backups,logs,scripts,init,migrations,seed,backend/target,frontend/dist,nginx}

echo "== result =="
docker --version
docker compose version
free -m
swapon --show
