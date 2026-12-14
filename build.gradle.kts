plugins {
    kotlin("jvm") version "2.4.21"
    id("org.jetbrains.intellij.platform") version "2.19.0"
}

group = "dev.jumpserverbridge.datagrip"
version = "0.0.1"

repositories {
    mavenCentral()
    intellijPlatform { defaultRepositories() }
}

dependencies {
    intellijPlatform {
        val localIde = providers.gradleProperty("localIdePath").orNull
        if (localIde != null) local(localIde) else datagrip("2026.2.6")
        bundledPlugin("com.intellij.database")
    }
    implementation("com.google.code.gson:gson:2.13.2")
    testImplementation(kotlin("stdlib"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.5")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher:1.10.5")
}

kotlin {
    jvmToolchain(25)
    compilerOptions { jvmDefault.set(org.jetbrains.kotlin.gradle.dsl.JvmDefaultMode.NO_COMPATIBILITY) }
}

tasks.test {
    useJUnitPlatform()
    testLogging { events("failed", "skipped") }
}

tasks.processResources {
    from("LICENSE") { into("META-INF") }
}

intellijPlatform {
    pluginConfiguration {
        id = "dev.jumpserverbridge.auth"
        name = "JumpServer Database Auth"
        version = project.version.toString()
        ideaVersion {
            sinceBuild = "262.10968.148"
            // Explicitly unset the Gradle plugin's default MAJOR.* upper bound.
            untilBuild = provider { null }
        }
    }
}
