# 运行时镜像：jar 由本地构建后上传（服务器内存不足以运行 Maven 构建）
FROM eclipse-temurin:17.0.13_11-jre-jammy
WORKDIR /app
# 按版本精确 COPY：target 目录残留多版本 jar 时，通配符会按字母序后者覆盖前者（DEC-052 教训）
ARG APP_VERSION
COPY target/allergy-platform-${APP_VERSION}.jar /app/app.jar
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx448m -XX:+UseSerialGC -XX:MaxMetaspaceSize=192m"
RUN mkdir -p /app/logs /app/data/rag/uploads
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Duser.timezone=Asia/Shanghai -jar /app/app.jar"]
