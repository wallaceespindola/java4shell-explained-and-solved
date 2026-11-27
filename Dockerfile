# Java4Shell check service: GET /health, GET /check. Runs the check against the JRE inside this image.
FROM eclipse-temurin:25-jdk AS build
WORKDIR /src
COPY examples/detect/Java4ShellCheck.java .
RUN javac -d /out Java4ShellCheck.java && java -cp /out Java4ShellCheck --self-test

FROM eclipse-temurin:25-jre
WORKDIR /app
COPY --from=build /out/ .
USER 10001
EXPOSE 8080
ENTRYPOINT ["java", "-cp", "/app", "Java4ShellCheck", "--serve", "8080"]
