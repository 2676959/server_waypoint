plugins {
    id("java")
    id("xyz.jpenilla.run-paper") version "3.0.2"
    id("io.papermc.paperweight.userdev") version "2.0.0-beta.21"
    id("com.gradleup.shadow")
    id("com.modrinth.minotaur")
}

group = "_959.server_waypoint"
val mod_version: String by project
val mod_id: String by project
val mcVersion : String by project
val mcVersionRange : String by project
val targetJavaVersion = if (stonecutter.eval(stonecutter.current.version, ">=26.1")) 25 else 21

base {
    archivesName.set("$mod_id-$mod_version-paper-mc$mcVersionRange")
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://oss.sonatype.org/content/groups/public/")
}

dependencies {
    compileOnly("net.luckperms:api:5.5")
    testImplementation("net.luckperms:api:5.5")
    val paperApiVersion : String by project
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    paperweight.paperDevBundle(paperApiVersion)
    implementation("org.bstats:bstats-bukkit:3.2.1")
    implementation(project(":common"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks {
    runServer {
        // Configure the Minecraft version for our task.
        // This is the only required configuration besides applying the plugin.
        // Your plugin's jar (or shadowJar if present) will be used automatically.
        minecraftVersion(mcVersion)
    }
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    relocate("com.southernstorm.noise", "_959.server_waypoint.internal.noisekk")
    configurations = listOf(project.configurations.runtimeClasspath.get())
    dependencies {
        exclude { it.moduleGroup != "org.bstats" && it.moduleName != "common" && it.moduleName != "cross-server"
                && !(it.moduleGroup == "org.signal.forks" && it.moduleName == "noise-java") }
    }
    relocate("org.bstats", "${project.group}.internal.bstats")
    archiveClassifier.set("")
    from(rootProject.file("LICENSE")) {
        rename { "${it}_server_waypoint" }
    }
}

// Sprite objects in chat exist from 1.21.9; older targets never read the sprite table.
if (stonecutter.eval(stonecutter.current.version, "<1.21.9")) {
    tasks.shadowJar {
        exclude("assets/server_waypoint/chat-sprites.json", "_959/server_waypoint/text/chat/VanillaChatSprites.class")
    }
}

tasks.processResources {
    inputs.property("version", mod_version)
    inputs.property("mcVersion", mcVersion)
    filesMatching(listOf("paper-plugin.yml")) {
        expand(
            "version" to mod_version,
            "mcVersion" to mcVersion
        )
    }
}

tasks.test {
    useJUnitPlatform()
    systemProperty("server_waypoint.test.gameVersions", project.property("modrinthGameVersions"))
}

if (stonecutter.current.version == "1.21.11") {
    val foliaLiveTestLoad = sourceSets.create("foliaLiveTestLoad") {
        java.setSrcDirs(listOf(rootProject.file("paper/src/foliaLiveTestLoad/java")))
        resources.setSrcDirs(listOf(rootProject.file("paper/src/foliaLiveTestLoad/resources")))
        compileClasspath += sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath
    }

    tasks.register<Jar>("foliaLiveTestLoadJar") {
        group = "verification"
        description = "Builds the development-only bounded Folia region-load plugin."
        archiveBaseName.set("server-waypoint-folia-live-test-load")
        archiveVersion.set("")
        from(foliaLiveTestLoad.output)
        dependsOn(tasks.named("foliaLiveTestLoadClasses"))
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    }
    targetCompatibility = JavaVersion.toVersion(targetJavaVersion)
    sourceCompatibility = JavaVersion.toVersion(targetJavaVersion)
}

// First native probe anchor only. Production source sets and JARs are unchanged.
if (stonecutter.current.version == "1.21.11") {
    val performanceProbe = sourceSets.create("performanceProbe") {
        java.setSrcDirs(listOf(rootProject.file("paper/src/performanceProbe/java")))
        resources.setSrcDirs(listOf(rootProject.file("paper/src/performanceProbe/resources")))
        compileClasspath += sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath
    }
    val probeAgentLibraries by configurations.creating
    val probeContract by configurations.creating
    evaluationDependsOn(":cross-server")
    val probeContractTask = project(":cross-server").tasks.named("performanceProbeContractJar")
    dependencies {
        add(performanceProbe.compileOnlyConfigurationName, files(probeContractTask))
        add(performanceProbe.compileOnlyConfigurationName, "org.ow2.asm:asm:9.8")
        add(probeAgentLibraries.name, "org.ow2.asm:asm:9.8")
        add(probeContract.name, files(probeContractTask))
    }
    tasks.register<Jar>("performanceProbeJar") {
        group = "verification"
        archiveBaseName.set("server-waypoint-performance-paper")
        archiveVersion.set("")
        archiveClassifier.set("probe")
        manifest.attributes["Premain-Class"] = "_959.server_waypoint.perf.paper.CommandTreeAgent"
        from(performanceProbe.output)
        from(probeAgentLibraries.map { zipTree(it) })
        from(probeContract.map { zipTree(it) })
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    }
}

artifacts {
    archives(tasks.shadowJar)
}

tasks.withType<JavaCompile>().configureEach {
    options.release.set(targetJavaVersion)
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
}

apply(from = rootProject.file("gradle/noise-packaging.gradle.kts"))
