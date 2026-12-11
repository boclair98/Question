FROM docker.io/library/eclipse-temurin:17-jdk-jammy AS build
WORKDIR /workspace
COPY gradlew settings.gradle build.gradle ./
COPY gradle ./gradle
RUN sed -i 's/\r$//' gradlew && chmod +x gradlew
COPY src ./src
COPY docs/ui-system.md ./docs/ui-system.md
RUN ./gradlew --no-daemon bootJar

FROM docker.io/library/eclipse-temurin:17-jre-jammy
RUN groupadd --gid 10001 question && useradd --uid 10001 --gid question --no-create-home question
WORKDIR /app
COPY --from=build --chown=10001:10001 /workspace/build/libs/*-SNAPSHOT.jar /app/question.jar
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=65 -XX:+UseSerialGC -Dfile.encoding=UTF-8 -Duser.timezone=UTC"
USER 10001:10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/question.jar"]
