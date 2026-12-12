import org.jetbrains.compose.desktop.application.dsl.TargetFormat
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.jetbrains.kotlin.jvm)
    alias(libs.plugins.compose.multiplatform)
    alias(libs.plugins.compose.compiler)
}

val composeVersion = libs.versions.compose.multiplatform.get()

java {
    sourceCompatibility = JavaVersion.VERSION_21
    targetCompatibility = JavaVersion.VERSION_21

    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

kotlin {
    compilerOptions {
        jvmTarget = JvmTarget.JVM_21
    }
}

// The skiko "runtime-all" bundle carries natives for every desktop OS and is a
// ~40 MB download; a build only needs the natives for the OS it runs on. The
// Windows natives are vendored under libs/ so the preview builds offline; when
// they are absent the dependency is resolved from Maven instead.
configurations.configureEach {
    exclude(group = "org.jetbrains.skiko", module = "skiko-awt-runtime-all")
}

dependencies {
    implementation(project(":capy"))
    implementation(project(":mallet"))

    val skikoNatives = file("libs/skiko-awt-runtime-windows-x64-0.156.1.jar")

    if (skikoNatives.exists()) {
        runtimeOnly(files(skikoNatives))
    } else {
        runtimeOnly("org.jetbrains.skiko:skiko-awt-runtime-windows-x64:0.156.1")
    }

    implementation("org.jetbrains.compose.ui:ui:$composeVersion")
    implementation("org.jetbrains.compose.foundation:foundation:$composeVersion")
    implementation("org.jetbrains.compose.material3:material3:$composeVersion")

    implementation(libs.kotlinx.coroutines.core)
    implementation(libs.kotlinx.serialization.json)
    implementation(libs.okhttp.client)
    implementation(libs.sqldelight.sqlite.driver)
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-swing:1.11.0")

    testImplementation(kotlin("test"))
    testImplementation(libs.tests.junit)
    testImplementation(libs.tests.kotlinx.coroutines)
}

compose.desktop {
    application {
        mainClass = "com.capyreader.desktop.MainKt"

        nativeDistributions {
            targetFormats(TargetFormat.Msi)
            packageName = "Capy"
            packageVersion = "1.0.0"
            description = "Capy desktop preview"
            vendor = "Capy"
        }
    }
}

// Seeds a local account from a feed URL, so the preview has content without a
// sync service: ./gradlew :desktop:seed -Pfeed=http://localhost:8765/feed.xml
tasks.register<JavaExec>("seed") {
    group = "application"
    mainClass.set("com.capyreader.desktop.SeedMainKt")
    classpath = sourceSets["main"].runtimeClasspath
    args(providers.gradleProperty("feed").getOrElse("http://localhost:8765/feed.xml"))
}
