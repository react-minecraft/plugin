pluginManagement {

    repositories {

        maven("https://maven.fabricmc.net/")
        gradlePluginPortal()
        mavenCentral()

    }

}

rootProject.name = "react"

include("api", "common")

// Publishing the libraries does not require configuring a game client or resolving platform SDKs.
if (providers.gradleProperty("react.librariesOnly").orNull != "true") {
    include(
        "platform:bukkit",
        "platform:folia",
        "platform:fabric",
        "platform:minestom",
        "platform:sponge"
    )
}

dependencyResolutionManagement {

    versionCatalogs {

        create("libs") {

            from(files("libs.versions.toml"))

        }

    }

}
