#!/bin/sh
# Runs the same checks as CI without Gradle, using only kotlinc and java: `sh tools/check.sh`
# (Gradle runs them as `./gradlew :parser:checks :engine:checks`.)
set -e
cd "$(dirname "$0")/.."
kotlinc parser/src/main/kotlin parser/src/test/kotlin -include-runtime -d /tmp/parser-checks.jar
java -cp /tmp/parser-checks.jar sched.parser.ParserChecksKt
kotlinc parser/src/main/kotlin engine/src/main/kotlin engine/src/test/kotlin -include-runtime -d /tmp/engine-checks.jar
java -cp /tmp/engine-checks.jar sched.engine.EngineChecksKt

sh tools/scan.sh

# Optional: type-check the app against an Android platform jar, with the parser hidden from it as Gradle hides it.
# Not a build (no resources, no dexing), but it catches most compile errors before CI. Set ANDROID_JAR to use it.
if [ -n "$ANDROID_JAR" ]; then
    rm -rf /tmp/check-parser /tmp/check-engine /tmp/check-app
    kotlinc parser/src/main/kotlin -d /tmp/check-parser
    kotlinc engine/src/main/kotlin -cp /tmp/check-parser -d /tmp/check-engine
    # Compose and AndroidX are not on the platform jar: those files are left to CI (and to tools/apicheck.py).
    plain=$(grep -rL "import androidx\." app/src/main/kotlin --include=*.kt)
    # The activities use Compose; stand-ins with their names let the adapters that open them be checked.
    mkdir -p /tmp/check-stub && echo "package sched.app; class MainActivity : android.app.Activity(); class CaptureActivity : android.app.Activity()" > /tmp/check-stub/MainActivity.kt
    # The app's R class comes from the build; a stand-in with every id and layout in res/ lets the widget code be checked.
    { echo "package sched.app"; echo "object R {"
      echo "  object id {"; grep -rhoE '@\+id/[a-z_0-9]+' app/src/main/res | sed 's#@+id/##' | sort -u | sed 's/.*/    const val & = 0/'; echo "  }"
      echo "  object layout {"; ls app/src/main/res/layout | sed 's/\.xml$//' | sed 's/.*/    const val & = 0/'; echo "  }"
      echo "  object drawable {"; ls app/src/main/res/drawable | sed 's/\.xml$//' | sed 's/.*/    const val & = 0/'; echo "  }"
      echo "  object dimen {"; grep -ohE '<dimen name="[a-z_0-9]+"' app/src/main/res/values/dimens.xml | sed 's/<dimen name="//; s/"//' | sed 's/.*/    const val & = 0/'; echo "  }"
      echo "  object color {"; grep -ohE '<color name="[a-z_0-9]+"' app/src/main/res/values/colors.xml | sed 's/<color name="//; s/"//' | sed 's/.*/    const val & = 0/'; echo "  }"
      echo "}"; } > /tmp/check-stub/R.kt
    kotlinc $plain /tmp/check-stub/MainActivity.kt /tmp/check-stub/R.kt -cp "$ANDROID_JAR:/tmp/check-engine" -jvm-target 17 -d /tmp/check-app
    python3 tools/rescheck.py app/src/main "$ANDROID_JAR"
    echo "ok    app adapters type-check against $(basename "$(dirname "$ANDROID_JAR")") ($(echo $plain | wc -w) files without AndroidX)"
fi
