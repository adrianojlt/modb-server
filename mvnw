#!/bin/sh
#
# Apache Maven Wrapper startup script
#

if [ -z "$JAVA_HOME" ] ; then
  JAVACMD=`which java`
  if [ -z "$JAVACMD" ] ; then
    echo "Cannot find a Java JDK. Please set either set JAVA_HOME or ensure java is in your PATH."
    exit 1
  fi
else
  JAVACMD="$JAVA_HOME/bin/java"
  if [ ! -x "$JAVACMD" ] ; then
    echo "JAVA_HOME is set to an invalid directory: $JAVA_HOME"
    exit 1
  fi
fi

# Determine the project base directory
MAVEN_PROJECTBASEDIR=${MAVEN_BASEDIR:-"$(cd "$(dirname "$0")" && pwd)"}

MAVEN_OPTS="${MAVEN_OPTS} -Dmaven.multiModuleProjectDirectory=${MAVEN_PROJECTBASEDIR}"

WRAPPER_LAUNCHER=org.apache.maven.wrapper.MavenWrapperMain
WRAPPER_JAR="$MAVEN_PROJECTBASEDIR/.mvn/wrapper/maven-wrapper.jar"
WRAPPER_PROPERTIES="$MAVEN_PROJECTBASEDIR/.mvn/wrapper/maven-wrapper.properties"

DOWNLOAD_URL=$(grep distributionUrl "$WRAPPER_PROPERTIES" | sed 's/distributionUrl=//')

# Download maven-wrapper.jar if not present
if [ ! -f "$WRAPPER_JAR" ]; then
  WRAPPER_JAR_URL=$(grep wrapperUrl "$WRAPPER_PROPERTIES" | sed 's/wrapperUrl=//')
  echo "Downloading $WRAPPER_JAR_URL"
  if command -v curl > /dev/null; then
    curl -o "$WRAPPER_JAR" "$WRAPPER_JAR_URL" 2>/dev/null
  elif command -v wget > /dev/null; then
    wget -q -O "$WRAPPER_JAR" "$WRAPPER_JAR_URL"
  else
    echo "Cannot download maven-wrapper.jar. Please install curl or wget."
    exit 1
  fi
fi

exec "$JAVACMD" \
  $MAVEN_OPTS \
  -classpath "$WRAPPER_JAR" \
  "-Dmaven.home=${M2_HOME}" \
  "-Dmaven.multiModuleProjectDirectory=${MAVEN_PROJECTBASEDIR}" \
  ${WRAPPER_LAUNCHER} "$@"
