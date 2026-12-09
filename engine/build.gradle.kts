plugins { kotlin("jvm") }

dependencies {
    // The parser is an implementation detail of the engine: the app cannot see it.
    implementation(project(":parser"))
}
kotlin {
    jvmToolchain(21)
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(17)
}

// Plain Kotlin, no test framework needed: `./gradlew :engine:checks`
tasks.register<JavaExec>("checks") {
    classpath = sourceSets["test"].runtimeClasspath
    mainClass.set("sched.engine.EngineChecksKt")
}
