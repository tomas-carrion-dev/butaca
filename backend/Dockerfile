# The images of core and of the provider simulator: one target for each.
# The tests do not run here. CI runs them with ./mvnw verify

# Maven of the image, not the wrapper: without unzip, the wrapper downloads another file and its
# checksum fails. The version is the one of the wrapper
FROM maven:3.10.3-eclipse-temurin-25@sha256:76d19431f9ac48f100fc7b0ba10590c643816dfbe302edc8edeca954c4772cbd AS sources
WORKDIR /sources
COPY . .
# With a fixed date in the files of a jar, the same code always gives the same layer
ENV MAVEN_ARGS="--batch-mode --no-transfer-progress -Dmaven.test.skip -Dspotless.check.skip \
-Dcheckstyle.skip -Djacoco.skip -Dproject.build.outputTimestamp=2026-01-01T00:00:00Z"

FROM sources AS core-layers
RUN --mount=type=cache,target=/root/.m2 mvn package --projects core --also-make
RUN cp core/target/core-*.jar /app.jar && \
    java -Djarmode=tools -jar /app.jar extract --layers --destination /layers

FROM sources AS provider-simulator-layers
RUN --mount=type=cache,target=/root/.m2 mvn package --projects provider-simulator --also-make
RUN cp provider-simulator/target/provider-simulator-*-exec.jar /app.jar && \
    java -Djarmode=tools -jar /app.jar extract --layers --destination /layers

FROM busybox:1.37-musl@sha256:ab3c17bffe320906cb217e1ef8d840a2c188a4a133b53216f6f10acb6360981d AS busybox

# Java and nothing else: no shell and no package manager. It runs as the user 65532
FROM gcr.io/distroless/java25-debian13:nonroot@sha256:1824306a43ade0e23658a606e8b6bd4422778a5e5d437cfc7c4035dce32396ca AS runtime
# For the health checks. This program acts as wget because of its name
COPY --from=busybox /bin/busybox /usr/bin/wget
WORKDIR /app
# One JSON object per line, and nothing that is not JSON
ENV LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs SPRING_MAIN_BANNERMODE=off
# The other half is for classes, threads and buffers. The default heap is only a quarter
ENTRYPOINT ["/usr/bin/java", "-XX:MaxRAMPercentage=50", "-jar", "app.jar"]

# The layers go from the one that changes least to the one that changes most
FROM runtime AS core
COPY --from=core-layers /layers/dependencies/ ./
COPY --from=core-layers /layers/spring-boot-loader/ ./
COPY --from=core-layers /layers/snapshot-dependencies/ ./
COPY --from=core-layers /layers/application/ ./
EXPOSE 8091

FROM runtime AS provider-simulator
COPY --from=provider-simulator-layers /layers/dependencies/ ./
COPY --from=provider-simulator-layers /layers/spring-boot-loader/ ./
COPY --from=provider-simulator-layers /layers/snapshot-dependencies/ ./
COPY --from=provider-simulator-layers /layers/application/ ./
EXPOSE 8092
