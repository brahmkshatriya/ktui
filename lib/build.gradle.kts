import org.gradle.api.publish.maven.MavenPublication
import org.gradle.jvm.tasks.Jar

plugins {
    kotlin("multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    `maven-publish`
}

kotlin {
    explicitApi()
    jvmToolchain(21)

    jvm()
    linuxX64()
    linuxArm64()
    mingwX64()
    macosArm64()

    applyDefaultHierarchyTemplate()

    sourceSets {
        val posixMain = create("posixMain") {
            dependsOn(nativeMain.get())
        }
        linuxMain {
            dependsOn(posixMain)
        }
        macosMain {
            dependsOn(posixMain)
        }

        commonMain.dependencies {
            api("org.jetbrains.compose.runtime:runtime:1.14.0-alpha01")
            api("org.jetbrains.kotlinx:kotlinx-coroutines-core:1.11.0")
        }
        commonTest.dependencies {
            implementation(kotlin("test"))
            implementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.11.0")
        }
    }
}

val javadocJar = tasks.register<Jar>("javadocJar") {
    description = "Packages a stub Javadoc JAR from README.md for Maven publishing."
    archiveClassifier.set("javadoc")
    from(rootProject.file("README.md"))
}

publishing.publications.withType<MavenPublication>().configureEach {
    artifact(javadocJar)
    pom {
        name.set("ktui")
        description.set(
            "Kotlin Multiplatform Compose-Runtime Terminal UI & interactive CLI console library",
        )
        url.set("https://github.com/brahmkshatriya/ktui")
        inceptionYear.set("2026")
        licenses {
            license {
                name.set("The Apache Software License, Version 2.0")
                url.set("https://www.apache.org/licenses/LICENSE-2.0.txt")
                distribution.set("repo")
            }
        }
        developers {
            developer {
                id.set("brahmkshatriya")
                name.set("Shivam Brahmkshatriya")
                url.set("https://github.com/brahmkshatriya")
            }
        }
        scm {
            url.set("https://github.com/brahmkshatriya/ktui")
            connection.set("scm:git:https://github.com/brahmkshatriya/ktui.git")
            developerConnection.set("scm:git:ssh://git@github.com/brahmkshatriya/ktui.git")
        }
    }
}
