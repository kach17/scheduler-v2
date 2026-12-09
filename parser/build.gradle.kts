plugins { kotlin("jvm") }

kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

// Plain Kotlin, no test framework needed: `./gradlew :parser:checks`
tasks.register<JavaExec>("checks") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("sched.parser.ParserChecksKt")
}
