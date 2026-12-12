#!/usr/bin/env bash
export JAVA_HOME=~/.sdkman/candidates/java/current
export MVNW_REPOURL=https://maven-central.storage-download.googleapis.com/maven2
export M3_VERSION=$(curl --connect-timeout 10 --max-time 60 -Ls -o /dev/null -w %{url_effective} https://github.com/apache/maven/releases/latest | sed 's,https://github.com/apache/maven/releases/tag/maven-,,g')
curl --connect-timeout 10 --max-time 60 -fsIo /dev/null "$MVNW_REPOURL/org/apache/maven/apache-maven/${M3_VERSION}/apache-maven-${M3_VERSION}-bin.zip" || export MVNW_REPOURL=https://repo.maven.apache.org/maven2
./mvnw -B -s .github/maven-settings.xml deploy -DskipTests -Dfindbugs.skip=true -Dpmd.skip=true -Dcheckstyle.skip=true -Dsigning.disabled=true -DaltDeploymentRepository=jitci::file:///home/jitpack/deploy --no-transfer-progress
