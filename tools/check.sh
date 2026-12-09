#!/bin/sh
# Runs the same checks as CI without Gradle, using only kotlinc and java: `sh tools/check.sh`
# (Gradle runs them as `./gradlew :parser:checks :engine:checks`.)
set -e
cd "$(dirname "$0")/.."
kotlinc parser/src/main/kotlin parser/src/test/kotlin -include-runtime -d /tmp/parser-checks.jar
java -cp /tmp/parser-checks.jar sched.parser.ParserChecksKt
kotlinc parser/src/main/kotlin engine/src/main/kotlin engine/src/test/kotlin -include-runtime -d /tmp/engine-checks.jar
java -cp /tmp/engine-checks.jar sched.engine.EngineChecksKt

# Module boundaries beyond what the build enforces: the parser knows nothing of the engine, and neither knows Android.
if grep -rn "import sched.engine\|import android" parser/src engine/src | grep -v "^engine/src.*import sched.engine"; then
    echo "FAIL  a module imports something it must not"; exit 1
fi
echo "ok    module boundaries"
