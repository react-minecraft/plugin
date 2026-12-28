import util.expandPluginDescriptor

plugins {
    id("java-library")
    id("react.base-conventions")
    id("react.shadow-conventions")
    id("react.runtime-libraries")
}

repositories {
    maven {
        url = uri("https://hub.spigotmc.org/nexus/content/repositories/snapshots/")
    }

    maven {
        url = uri("https://libraries.minecraft.net/")
        content {
            includeModule("com.mojang", "brigadier")
        }
    }

    maven {
        url = uri("https://repo.extendedclip.com/content/repositories/placeholderapi/")
    }
}

val packetEventsBundle by configurations.creating {
    isTransitive = true
}

dependencies {

    api(project(":common"))
    implementation(libs.bstats.bukkit)

    compileOnly(libs.spigot.api)
    compileOnly(libs.adventure.api)
    compileOnly("net.kyori:adventure-text-serializer-legacy:4.10.0")
    compileOnly(libs.slf4j.api)
    compileOnly(libs.placeholderapi)
    compileOnly(libs.packetevents)
    compileOnly(libs.cloud.paper)
    compileOnly(libs.brigadier)
    compileOnly(libs.xseries)
    compileOnly(libs.schedula.bukkit)
    compileOnly("io.netty:netty-transport:4.2.22.Final")
    add("packetEventsBundle", libs.packetevents)
    add("packetEventsBundle", libs.adventure.api)
    add("packetEventsBundle", "net.kyori:adventure-text-serializer-legacy:4.10.0")

    testImplementation(libs.spigot.api)
    testImplementation(libs.adventure.api)
    testImplementation("net.kyori:adventure-text-serializer-legacy:4.10.0")
    testImplementation("io.netty:netty-transport:4.2.22.Final")

}

java {
    sourceCompatibility = JavaVersion.VERSION_16
    targetCompatibility = JavaVersion.VERSION_16
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(16)
}

sourceSets {
    main {
        resources {
            srcDir(project(":common").file("src/main/resources"))
        }
    }
}

tasks {

    named<ProcessResources>("processResources") {
        expandPluginDescriptor(rootProject.version.toString(), "com.g4vrk.react.bukkit.SpigotPlugin")
    }

    named<Jar>("jar") {
        archiveClassifier.set("adapter")
        destinationDirectory.set(layout.buildDirectory.dir("intermediates"))
        exclude("plugin.yml")
    }

}
