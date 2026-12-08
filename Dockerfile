# Backend Spring Boot (API /api/**). Build: docker build -t silicocare-backend .
# Chạy kèm Postgres và service AI bằng deploy/docker-compose.yml.

# ---------- build ----------
FROM eclipse-temurin:21-jdk AS build
WORKDIR /src
COPY .mvn .mvn
COPY mvnw pom.xml ./
# Tải dependency trước (lớp cache riêng: sửa code không phải tải lại)
RUN chmod +x mvnw && ./mvnw -q -B dependency:go-offline
COPY src src
RUN ./mvnw -q -B -DskipTests package && cp target/*.jar /src/app.jar

# ---------- run ----------
FROM eclipse-temurin:21-jre
RUN groupadd --system app && useradd --system --gid app --home /app app \
    && mkdir -p /data/images && chown -R app:app /data
WORKDIR /app
COPY --from=build --chown=app:app /src/app.jar app.jar
# Ảnh X-quang lưu ở volume /data/images; JVM dùng tối đa 75% bộ nhớ container.
ENV APP_STORAGE_IMAGES_DIR=/data/images \
    JAVA_OPTS="-XX:MaxRAMPercentage=75 -Djava.security.egd=file:/dev/./urandom"
USER app
EXPOSE 8080
VOLUME ["/data/images"]
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
