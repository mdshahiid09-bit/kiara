#!/usr/bin/env sh
# Gradle wrapper launcher for KIARA.
# In GitHub Actions, gradle/actions/setup-gradle@v4 provisions Gradle 8.9 automatically.
# On local machines with gradle installed, delegates directly if wrapper jar is absent.
APP_HOME=$(cd "$(dirname "$0")" && pwd)
if [ -f "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" ]; then
    exec java -Xmx2048m -classpath "$APP_HOME/gradle/wrapper/gradle-wrapper.jar" org.gradle.wrapper.GradleWrapperMain "$@"
elif command -v gradle >/dev/null 2>&1; then
    exec gradle "$@"
else
    echo "ERROR: gradle-wrapper.jar not present and 'gradle' not found in PATH." >&2
    echo "Use GitHub Actions (recommended) or run 'gradle wrapper --gradle-version 8.9' once on a desktop." >&2
    exit 1
fi
