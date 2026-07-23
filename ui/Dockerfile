# Образ веб-интерфейса (Spring Boot 2.1, Java 8).
# Контекст сборки — корень репозитория: docker build -f ui/Dockerfile .

FROM maven:3.6.2-jdk-8 AS build
WORKDIR /build
COPY ui/pom.xml .
RUN mvn -B -q dependency:go-offline
COPY ui/src ./src
RUN mvn -B -q package -DskipTests

FROM openjdk:8u232-jre
RUN useradd --system readdx
COPY --from=build /build/target/read-dx-ui.jar /opt/readdx/read-dx-ui.jar
USER readdx
EXPOSE 8080
ENTRYPOINT ["java", "-XX:+UseContainerSupport", "-XX:MaxRAMPercentage=75.0", "-jar", "/opt/readdx/read-dx-ui.jar"]
