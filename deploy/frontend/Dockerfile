# 运行时镜像：dist 由本地构建后上传（VITE_BASE=/yaoanjian/ VITE_API_BASE=/yaoanjian/api）
FROM nginx:1.27-alpine
COPY dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf
EXPOSE 80
