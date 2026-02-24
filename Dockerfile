FROM maven:3.9-eclipse-temurin-17 AS build
WORKDIR /app
COPY pom.xml .
RUN mvn dependency:go-offline -B
COPY src ./src
RUN mvn package -DskipTests -B

FROM eclipse-temurin:17-jre-alpine
WORKDIR /app
RUN addgroup -S sipai && adduser -S sipai -G sipai
COPY --from=build /app/target/sip-ai-voice-agent-1.0.0-SNAPSHOT.jar app.jar
RUN mkdir logs && chown sipai:sipai logs
USER sipai
EXPOSE 5060/udp 5060/tcp 20000-20100/udp
ENTRYPOINT ["java", "-jar", "app.jar"]
