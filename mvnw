#!/bin/sh
# ----------------------------------------------------------------------------
# Maven Wrapper script (POSIX)
# ----------------------------------------------------------------------------

MAVEN_PROJECTBASEDIR="$(cd "$(dirname "$0")" && pwd -P)"

WRAPPER_DIR="$MAVEN_PROJECTBASEDIR/.mvn/wrapper"
WRAPPER_JAR="$WRAPPER_DIR/maven-wrapper.jar"
PROPS_FILE="$WRAPPER_DIR/maven-wrapper.properties"

if [ ! -f "$PROPS_FILE" ]; then
  echo "Missing $PROPS_FILE" >&2
  exit 1
fi

distributionUrl=$(grep -E '^distributionUrl=' "$PROPS_FILE" | cut -d'=' -f2-)
wrapperUrl=$(grep -E '^wrapperUrl=' "$PROPS_FILE" | cut -d'=' -f2-)

if [ ! -f "$WRAPPER_JAR" ]; then
  echo "Downloading Maven Wrapper jar..."
  mkdir -p "$WRAPPER_DIR"
  curl -fsSL "$wrapperUrl" -o "$WRAPPER_JAR" || exit 1
fi

exec java -Djava.net.preferIPv4Stack=true -classpath "$WRAPPER_JAR" -Dmaven.multiModuleProjectDirectory="$MAVEN_PROJECTBASEDIR" org.apache.maven.wrapper.MavenWrapperMain -s "$MAVEN_PROJECTBASEDIR/.mvn/settings.xml" "$@"
