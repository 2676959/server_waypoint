pluginManagement {
    resolutionStrategy {
        eachPlugin {
            // Resolve the settings plugin without the separate Stonecutter marker POM.
            if (requested.id.id == "dev.kikugie.stonecutter" && requested.version != null) {
                useModule("dev.kikugie:stonecutter:${requested.version}")
            }
        }
    }

    repositories {
        maven("https://maven.kikugie.dev/releases") {
            name = "KikuGie Releases"
            content { includeModule("dev.kikugie", "stonecutter") }
        }
        mavenCentral()
        gradlePluginPortal()
        maven("https://maven.fabricmc.net/") { name = "Fabric" }
        maven("https://maven.minecraftforge.net/") { name = "MinecraftForge" }
        maven("https://maven.neoforged.net/releases/") { name = "NeoForged" }
        maven("https://repo.spongepowered.org/repository/maven-public/") { name = "SpongePowered" }
        maven("https://maven.kikugie.dev/snapshots") { name = "KikuGie Snapshots" }
        maven("https://maven.parchmentmc.org") { name = "ParchmentMC" }
    }
}

plugins {
    id("dev.kikugie.stonecutter") version "0.10.1"
}

stonecutter {
    kotlinController = true
    centralScript = "build.gradle.kts"

    // Subproject configuration
    create("mods") {
        fun mc(loader: String, vararg versions: String) {
            for (minecraftVersion in versions) {
                version("$minecraftVersion-$loader", minecraftVersion)
            }
        }
        mc("fabric",
            "1.20.1", "1.20.2", "1.20.4", "1.20.6",
            "1.21", "1.21.2", "1.21.3", "1.21.5", "1.21.6", "1.21.9", "1.21.11",
            "26.1.2", "26.2", "26.3", "26.4")
        // Defer 26.4 until NeoForge can transform Xaero's GuiMap without hitting the ASM 9.11 operation limit.
        mc("neoforge",
            "1.20.2", "1.20.4", "1.20.6",
            "1.21", "1.21.2", "1.21.3", "1.21.5", "1.21.6", "1.21.7", "1.21.9", "1.21.11",
            "26.1.2", "26.2", "26.3")
        // Forge does not publish a 1.21.2 loader, so there is no resolvable 1.21.2-forge target.
        mc("forge",
            "1.20.1", "1.20.2", "1.20.4", "1.20.6",
            "1.21", "1.21.3", "1.21.5", "1.21.6", "1.21.9", "1.21.11",
            "26.1.2", "26.2", "26.3", "26.4")

        mapBuilds { _, data ->
            val loader = data.project.substringAfterLast('-')
            when (data.project) {
                "1.20.2-neoforge" -> "neogradle.gradle.kts"
                "26.1.2-fabric", "26.2-fabric", "26.3-fabric", "26.4-fabric" -> "fabric-unobfuscated.gradle.kts"
                else -> "$loader.gradle.kts"
            }
        }
    }

    create("paper") {
        version("1.21-paper", "1.21")
        version("1.21.7-paper", "1.21.7") // Native dialog inputs and callbacks
        version("1.21.9-paper", "1.21.9") // created for item and player head objects in chat feedback
        // codes are identical with 1.21-paper, created because 1.21.11 complies the same method with different descriptor:
        // 1.21    : Transformation(Vector3f, Quaternionf, Vector3f, Quaternionf)
        // 1.21.11 : Transformation(Vector3fc, Quaternionfc, Vector3fc, Quaternionfc)
        version("1.21.11-paper", "1.21.11")
        version("26.2-paper", "26.2")
    }
}

rootProject.name = "server_waypoint"
include("cross-server")
include("common")
include("mods")
include("paper")

include("proxy-common")
include("velocity")
