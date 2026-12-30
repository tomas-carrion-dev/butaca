# The images of core and of the provider simulator: one target for each.
# The tests do not run here. CI runs them with ./mvnw verify

# Maven of the image, not the wrapper: without unzip, the wrapper downloads another file and its
# checksum fails. The version is the one of the wrapper
FROM maven:3.10.3-eclipse-temurin-25@sha256:76d19431f9ac48f100fc7b0ba10590c643816dfbe302edc8edeca954c4772cbd AS modules
WORKDIR /sources
# Maven needs every pom.xml. Each image then copies only its own sources, so a change in core does not
# build the simulator again
COPY pom.xml ./
COPY shared-kernel/pom.xml shared-kernel/
COPY contracts/pom.xml contracts/
COPY messaging/pom.xml messaging/
COPY web/pom.xml web/
COPY core/pom.xml core/
COPY provider-simulator/pom.xml provider-simulator/
# With a fixed date in the files of a jar, the same code always gives the same layer
ENV MAVEN_ARGS="--batch-mode --no-transfer-progress -Dmaven.test.skip -Dspotless.check.skip \
-Dcheckstyle.skip -Djacoco.skip -Dproject.build.outputTimestamp=2026-01-01T00:00:00Z"

# Both images are built at the same time, and Maven does not expect another one in its folder. With
# sharing=locked, the second one waits
FROM modules AS core-layers
COPY shared-kernel/src shared-kernel/src
COPY contracts/src contracts/src
COPY messaging/src messaging/src
COPY web/src web/src
COPY core/src core/src
# The tests of core use the simulator, so Maven builds it before core also here, where no test runs
COPY provider-simulator/src provider-simulator/src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn package --projects core --also-make
RUN cp core/target/core-*.jar /app.jar && \
    java -Djarmode=tools -jar /app.jar extract --layers --destination /layers

FROM modules AS provider-simulator-layers
COPY provider-simulator/src provider-simulator/src
RUN --mount=type=cache,target=/root/.m2,sharing=locked mvn package --projects provider-simulator --also-make
RUN cp provider-simulator/target/provider-simulator-*-exec.jar /app.jar && \
    java -Djarmode=tools -jar /app.jar extract --layers --destination /layers

FROM busybox:1.37-musl@sha256:ab3c17bffe320906cb217e1ef8d840a2c188a4a133b53216f6f10acb6360981d AS busybox

# Only what Java needs, without a package manager. It runs as the user 65532
FROM gcr.io/distroless/java25-debian13:nonroot@sha256:1824306a43ade0e23658a606e8b6bd4422778a5e5d437cfc7c4035dce32396ca AS runtime
# Only for the health checks: BusyBox acts as wget because of its name. With another name it is a shell,
# so whoever already runs code in the container can have one. The scan of the images does not see it:
# check its version by hand when its digest changes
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
