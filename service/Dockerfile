# Образ сервиса профилирования: Python (FastAPI) + модуль сегментации на Java 8.
# Контекст сборки — корень репозитория: docker build -f service/Dockerfile .

# --- Сборка модуля сегментации ---
FROM maven:3.6.2-jdk-8 AS splitter-build
WORKDIR /build
COPY splitter/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY splitter/src ./src
RUN mvn -B -q package -DskipTests

# --- Среда выполнения Java 8 ---
FROM openjdk:8u232-jre AS jre

# --- Итоговый образ ---
FROM python:3.8.1-slim-buster
ENV PYTHONDONTWRITEBYTECODE=1 \
    PYTHONUNBUFFERED=1 \
    JAVA_HOME=/opt/java/openjdk \
    PATH=/opt/java/openjdk/bin:$PATH \
    READDX_STORAGE_DIR=/data/storage \
    READDX_SPLITTER_JAR=/opt/readdx/read-dx-splitter.jar

COPY --from=jre /usr/local/openjdk-8 /opt/java/openjdk
COPY --from=splitter-build /build/target/read-dx-splitter.jar /opt/readdx/read-dx-splitter.jar

WORKDIR /app
COPY service/setup.py .
COPY service/readdx ./readdx
RUN pip install --no-cache-dir . \
    && useradd --system --home /app readdx \
    && mkdir -p /data/storage \
    && chown -R readdx /data

USER readdx
EXPOSE 8000
CMD ["hypercorn", "readdx.main:app", "--bind", "0.0.0.0:8000"]
