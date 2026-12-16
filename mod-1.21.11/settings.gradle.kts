// Standalone build: Loom pulls the whole Minecraft client, which the root build must not pay for.
pluginManagement {
    repositories {
        maven("https://maven.fabricmc.net/")
        gradlePluginPortal()
    }
}

rootProject.name = "piksel-optimized-1.21.11"
