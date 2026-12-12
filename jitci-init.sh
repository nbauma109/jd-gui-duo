#!/usr/bin/env bash
. ~/.sdkman/bin/sdkman-init.sh
sdk install java 25.0.1-oracle
sdk use java 25.0.1-oracle
export JAVA_HOME=~/.sdkman/candidates/java/current
export M3_VERSION=$(curl --connect-timeout 10 --max-time 60 -Ls -o /dev/null -w %{url_effective} https://github.com/apache/maven/releases/latest | sed 's,https://github.com/apache/maven/releases/tag/maven-,,g')
export MVNW_REPOURL=https://maven-central.storage-download.googleapis.com/maven2
curl --connect-timeout 10 --max-time 60 -fsIo /dev/null "$MVNW_REPOURL/org/apache/maven/apache-maven/${M3_VERSION}/apache-maven-${M3_VERSION}-bin.zip" || export MVNW_REPOURL=https://repo.maven.apache.org/maven2
mvn -B -s .github/maven-settings.xml wrapper:wrapper -Dmaven=${M3_VERSION} --no-transfer-progress
