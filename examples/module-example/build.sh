#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
if [ -z "${JAVA_HOME:-}" ]; then
  for candidate in /usr/lib/jvm/java-21-openjdk /usr/lib/jvm/java-17-openjdk /usr/lib/jvm/java-21-openjdk-amd64 /usr/lib/jvm/java-17-openjdk-amd64; do
    if [ -x "$candidate/bin/javac" ]; then
      export JAVA_HOME="$candidate"
      export PATH="$candidate/bin:$PATH"
      break
    fi
  done
fi
(cd ../.. && ./gradlew exampleModuleJar ${GRADLE_ARGS:---offline})
echo "Built $(pwd)/build/KestrelAC-ExampleModule.jar"
echo "Copy it to plugins/KestrelAC/modules/ and restart or run /kestrel reload"
