# 运行时镜像：jar 由本地构建后上传（服务器内存不足以运行 Maven 构建）
FROM eclipse-temurin:17.0.13_11-jre-jammy
WORKDIR /app
COPY target/allergy-platform-*.jar /app/app.jar
ENV TZ=Asia/Shanghai \
    JAVA_OPTS="-Xms128m -Xmx448m -XX:+UseSerialGC -XX:MaxMetaspaceSize=192m"
RUN mkdir -p /app/logs /app/data/rag/uploads
EXPOSE 8080
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -Duser.timezone=Asia/Shanghai -jar /app/app.jar"]
