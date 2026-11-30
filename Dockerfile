FROM eclipse-temurin:25-jdk AS build
WORKDIR /build
COPY --from=maven:3.9-eclipse-temurin-21 /usr/share/maven /usr/share/maven
COPY pom.xml .
COPY README.md .
COPY src src
COPY seed seed
RUN /usr/share/maven/bin/mvn -B package

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /build/target/booking-system-backend-*.jar app.jar
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-jar", "app.jar"]
