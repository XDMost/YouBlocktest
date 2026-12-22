// Сборка только для ПК: без Android SDK
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
    }
}

rootProject.name = "YouBlock-desktop"
rootProject.buildFileName = "build-desktop.gradle"

include(":core", ":desktop")
