// Сборка ПК: Gradle находит этот файл, если запустить его с -p desktop-build
pluginManagement {
    repositories {
        gradlePluginPortal()
        mavenCentral()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        maven("https://jitpack.io")
    }
    versionCatalogs {
        create("libs") {
            from(files("../gradle/libs.versions.toml"))
        }
    }
}

rootProject.name = "YouBlock-desktop"

include(":core", ":desktop")
project(":core").projectDir = file("../core")
project(":desktop").projectDir = file("../desktop")
