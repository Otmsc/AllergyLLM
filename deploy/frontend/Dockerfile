# 运行时镜像：dist 由本地构建后上传（VITE_BASE=/yaoanjian/ VITE_API_BASE=/yaoanjian/api）
FROM nginx:1.27-alpine
COPY dist /usr/share/nginx/html
# BUG-049: scp 上传会保留本地目录权限（可能 700），nginx worker 非 root 读不到 assets 导致 403 白屏
RUN chmod -R a+rX /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
COPY security-headers.conf /etc/nginx/snippets/security-headers.conf
EXPOSE 80
