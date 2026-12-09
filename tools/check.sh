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

# Only the kit touches Material: screens ask the kit, so the look changes in one place.
if grep -rln "import androidx.compose.material3" app/src/main/kotlin | grep -v "^app/src/main/kotlin/sched/app/kit/"; then
    echo "FAIL  Material imported outside the kit"; exit 1
fi
echo "ok    only the kit imports Material"

# Optional: type-check the app against an Android platform jar, with the parser hidden from it as Gradle hides it.
# Not a build (no resources, no dexing), but it catches most compile errors before CI. Set ANDROID_JAR to use it.
if [ -n "$ANDROID_JAR" ]; then
    rm -rf /tmp/check-parser /tmp/check-engine /tmp/check-app
    kotlinc parser/src/main/kotlin -d /tmp/check-parser
    kotlinc engine/src/main/kotlin -cp /tmp/check-parser -d /tmp/check-engine
    # Compose and AndroidX are not on the platform jar: those files are left to CI (and to tools/apicheck.py).
    plain=$(grep -rL "import androidx\." app/src/main/kotlin --include=*.kt)
    # The activity uses Compose; a stand-in with its name lets the adapters that open it be checked.
    mkdir -p /tmp/check-stub && echo "package sched.app; class MainActivity : android.app.Activity() { companion object { const val ITEM = \"item\"; const val AT = \"at\" } }" > /tmp/check-stub/MainActivity.kt
    kotlinc $plain /tmp/check-stub/MainActivity.kt -cp "$ANDROID_JAR:/tmp/check-engine" -jvm-target 17 -d /tmp/check-app
    echo "ok    app adapters type-check against $(basename "$(dirname "$ANDROID_JAR")") ($(echo $plain | wc -w) files without AndroidX)"
fi
