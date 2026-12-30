import org.gradle.api.publish.PublishingExtension

allprojects {
    group = providers.gradleProperty("GROUP").orElse("dev.brahmkshatriya.ktui").get()
    version = providers.gradleProperty("VERSION_NAME").orElse("0.1.0").get()
}

subprojects {
    plugins.withId("maven-publish") {
        extensions.configure<PublishingExtension> {
            repositories {
                maven {
                    name = "releaseShard"
                    url = rootProject.layout.buildDirectory.dir("maven-release-shard").get().asFile.toURI()
                }
            }
        }
    }
}
