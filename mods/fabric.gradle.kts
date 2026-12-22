plugins {
    id("net.fabricmc.fabric-loom-remap")
    id("com.gradleup.shadow")
    id("com.modrinth.minotaur")
    id("net.darkhax.curseforgegradle")
}

val minecraft = stonecutter.current.version
val loader = "fabric"
val targetJavaVersion = if (stonecutter.eval(stonecutter.current.version, ">=1.20.5")) 21 else 17
val mcVersionRange: String by project
val mod_id: String by project
val mod_name: String by project
val mod_description: String by project
val mod_version: String by project
val maven_group: String by project

group = maven_group

base {
    archivesName.set("$mod_id-$mod_version-$loader-mc$mcVersionRange")
}

loom {
    accessWidenerPath.set(rootProject.file("mods/src/main/resources/server_waypoint.accesswidener"))
}

stonecutter {
    constants.match(loader, "fabric", "neoforge", "forge")
    constants.put("voxelmap", project.hasProperty("voxelmap_fabric"))
    val usesTwentySixApi = eval(current.version, ">=26")
    val usesResourceLocation = eval(current.version, "<1.21.11")

    swaps["render_widget_method_swap"] = if (usesTwentySixApi) "extractWidgetRenderState" else "renderWidget"
    swaps["render_method_swap"] = if (usesTwentySixApi) "extractRenderState" else "render"
    swaps["payload_s2c_registry_swap"] = if (usesTwentySixApi) "clientboundPlay" else "playS2C"
    swaps["payload_c2s_registry_swap"] = if (usesTwentySixApi) "serverboundPlay" else "playC2S"
    val resourceLocationType = if (usesResourceLocation) "ResourceLocation" else "Identifier"
    swaps["resource_location_type_swap"] = resourceLocationType
    swaps["dimension_argument_type_swap"] = if (eval(current.version, ">=26.4")) "ResourceKey<Level>" else resourceLocationType
    swaps["mouseScrolled_swap"] = when {
        eval(current.version, "<=1.20.1") -> "mouseScrolled($1, $2, $3)"
        else -> "mouseScrolled($1, $2, $3, $4)"
    }

    replacements.regex(usesTwentySixApi, "gui_graphics_26") {
        replace("\\bGuiGraphics\\b", "GuiGraphicsExtractor", "\\bGuiGraphicsExtractor\\b", "GuiGraphics")
    }
    replacements.string(usesTwentySixApi, "gui_render_state_26") {
        replace("net.minecraft.client.gui.render.state.GuiElementRenderState", "net.minecraft.client.renderer.state.gui.GuiElementRenderState")
    }
    replacements.string(usesResourceLocation, "resource_location_import") {
        replace("net.minecraft.resources.Identifier", "net.minecraft.resources.ResourceLocation")
    }
    replacements.string(usesTwentySixApi, "fabric_key_mapping_import_26") {
        replace("net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper", "net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper")
    }
    replacements.string(usesTwentySixApi, "fabric_key_mapping_call_26") {
        replace("KeyBindingHelper.registerKeyBinding", "KeyMappingHelper.registerKeyMapping")
    }
}

sourceSets.main {
    java {
        exclude("_959/server_waypoint/forge")
        exclude("_959/server_waypoint/neoforge")
    }
    resources {
        exclude("META-INF")
        exclude("pack.mcmeta")
        exclude("server_waypoint-official.accesswidener")
    }
}

if (minecraft == "1.21.11") {
    val liveTestGameDirectory = providers.gradleProperty("foliaLiveTestGameDir")
    val liveTestUsername = providers.gradleProperty("foliaLiveTestUsername")
    val liveTestHost = providers.gradleProperty("foliaLiveTestHost").orElse("127.0.0.1")
    val liveTestPort = providers.gradleProperty("foliaLiveTestPort").orElse("25611")
    val liveTestRunDirectory = liveTestGameDirectory.orElse(
        rootProject.layout.buildDirectory.dir("folia-live-test/probe").map { it.asFile.absolutePath }
    ).map { path ->
        project.projectDir.toPath().relativize(file(path).toPath()).toString()
    }

    if (liveTestGameDirectory.isPresent) {
        loom.runs.named("client") {
            runDir(liveTestRunDirectory.get())
            if (liveTestUsername.isPresent) {
                programArgs("--username", liveTestUsername.get())
            }
            programArgs(
                "--quickPlayMultiplayer",
                "${liveTestHost.get()}:${liveTestPort.get()}"
            )
        }
    }

    val foliaLiveTestProbe = sourceSets.create("foliaLiveTestProbe") {
        java.setSrcDirs(listOf(rootProject.file("mods/src/foliaLiveTestProbe/java")))
        resources.setSrcDirs(listOf(rootProject.file("mods/src/foliaLiveTestProbe/resources")))
        compileClasspath += sourceSets.main.get().compileClasspath
        runtimeClasspath += output + sourceSets.main.get().runtimeClasspath.minus(sourceSets.main.get().output)
    }

    loom.runs.create("foliaLiveTestProbe") {
        client()
        name("Folia Live Test Probe")
        source(foliaLiveTestProbe)
        runDir(liveTestRunDirectory.get())
        programArgs(
            "--username", liveTestUsername.orElse("SWProbe").get(),
            "--quickPlayMultiplayer", "${liveTestHost.get()}:${liveTestPort.get()}"
        )
        property("serverWaypointProbe.mode", providers.gradleProperty("foliaLiveTestProbeMode").orElse("valid").get())
        property("serverWaypointProbe.selectedFrame", providers.gradleProperty("foliaLiveTestProbeFrame").orElse("1").get())
        property("serverWaypointProbe.waypoints", providers.gradleProperty("foliaLiveTestProbeWaypoints").orElse("4096").get())
    }

    tasks.named("compileFoliaLiveTestProbeJava") {
        dependsOn("stonecutterGenerate")
    }

    val proxyLifecycleTest = sourceSets.create("proxyLifecycleTest") {
        java.setSrcDirs(listOf(rootProject.file("mods/src/proxyLifecycleTest/java")))
        resources.setSrcDirs(listOf(rootProject.file("mods/src/proxyLifecycleTest/resources")))
        compileClasspath += sourceSets.main.get().output + sourceSets.main.get().compileClasspath
        runtimeClasspath += output + sourceSets.main.get().runtimeClasspath
    }

    val proxyLifecycleTestJar = tasks.register<Jar>("proxyLifecycleTestJar") {
        group = "verification"
        description = "Builds the development-only proxy lifecycle control mod."
        archiveBaseName.set("server-waypoint-proxy-lifecycle-test")
        archiveVersion.set("")
        archiveClassifier.set("dev")
        from(proxyLifecycleTest.output)
        dependsOn(tasks.named("proxyLifecycleTestClasses"))
    }

    tasks.register<net.fabricmc.loom.task.RemapJarTask>("remapProxyLifecycleTestJar") {
        group = "verification"
        description = "Remaps the development-only proxy lifecycle control mod."
        inputFile.set(proxyLifecycleTestJar.flatMap { it.archiveFile })
        archiveBaseName.set("server-waypoint-proxy-lifecycle-test")
        archiveVersion.set("")
        archiveClassifier.set("")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        sourceNamespace.set("named")
        targetNamespace.set("intermediary")
        classpath.from(proxyLifecycleTest.compileClasspath)
        addNestedDependencies.set(false)
        dependsOn(proxyLifecycleTestJar)
    }

    tasks.named("compileProxyLifecycleTestJava") {
        dependsOn("stonecutterGenerate")
    }

    val performanceProbe = sourceSets.create("performanceProbe") {
        java.setSrcDirs(listOf(rootProject.file("mods/src/performanceProbe/java")))
        resources.setSrcDirs(listOf(rootProject.file("mods/src/performanceProbe/resources/fabric")))
        java.exclude("_959/server_waypoint/perf/mods/forge")
        java.exclude("_959/server_waypoint/perf/mods/neoforge")
        compileClasspath += sourceSets.main.get().compileClasspath
        runtimeClasspath += output + compileClasspath
    }
    evaluationDependsOn(":cross-server")
    val probeContractTask = project(":cross-server").tasks.named("performanceProbeContractJar")
    val probeContract = configurations.create("performanceProbeContract")
    dependencies {
        add(performanceProbe.compileOnlyConfigurationName, files(probeContractTask))
        add(probeContract.name, files(probeContractTask))
    }
    tasks.named("compilePerformanceProbeJava") {
        dependsOn("stonecutterGenerate")
    }
    val performanceProbeJar = tasks.register<Jar>("performanceProbeJar") {
        group = "verification"
        description = "Builds the named development Fabric performance probe before remapping."
        archiveBaseName.set("server-waypoint-performance-fabric")
        archiveVersion.set("")
        archiveClassifier.set("dev")
        from(performanceProbe.output)
        from(probeContract.map { zipTree(it) })
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        dependsOn(tasks.named("performanceProbeClasses"))
    }
    tasks.register<net.fabricmc.loom.task.RemapJarTask>("remapPerformanceProbeJar") {
        group = "verification"
        description = "Remaps the test-only Fabric performance probe."
        inputFile.set(performanceProbeJar.flatMap { it.archiveFile })
        archiveBaseName.set("server-waypoint-performance-fabric")
        archiveVersion.set("")
        archiveClassifier.set("probe")
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        sourceNamespace.set("named")
        targetNamespace.set("intermediary")
        classpath.from(performanceProbe.compileClasspath)
        addNestedDependencies.set(false)
        dependsOn(performanceProbeJar)
    }
}

if (minecraft == "1.21.2") {
    configurations.configureEach {
        if (name == "modCompileClasspathMainMapped") {
            sourceSets.test.get().runtimeClasspath += this
        }
    }
}

repositories {
    exclusiveContent {
        forRepository {
            maven {
                name = "Modrinth"
                url = uri("https://api.modrinth.com/maven")
            }
        }
        filter {
            includeGroup("maven.modrinth")
        }
    }
    maven("https://maven.parchmentmc.org")
    maven("https://maven.neoforged.net/releases/")
    maven {
        name = "Xaero's Maven"
        url = uri("https://chocolateminecraft.com/maven")
        content {
            includeGroup("xaero.lib")
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraft")
    mappings(loom.officialMojangMappings())

    implementation(project(":common"))
    addAdventureSerializerDependency()

    val fabric_api: String by project
    val fabric_loader: String by project
    val fabric_permissions_api: String by project
    val xaeros_minimap_fabric: String by project
    val xaeros_world_map_fabric: String by project
    val voxelmap_fabric: String by project
    val modmenu: String by project

    modImplementation("net.fabricmc:fabric-loader:$fabric_loader")
    modImplementation("net.fabricmc.fabric-api:fabric-api:$fabric_api")
    modImplementation("me.lucko:fabric-permissions-api:$fabric_permissions_api") {
        exclude("net.fabricmc.fabric-api")
    }

    if (project.hasProperty("xaerolib_fabric")) {
        modImplementation("xaero.lib:xaerolib-fabric-$minecraft:${property("xaerolib_fabric")}") {
            exclude("net.fabricmc")
            exclude("net.fabricmc.fabric-api")
        }
    }

    if (minecraft == "1.21.2") {
        modCompileOnly("maven.modrinth:xaeros-minimap:$xaeros_minimap_fabric")
        modCompileOnly("maven.modrinth:xaeros-world-map:$xaeros_world_map_fabric")
    } else {
        modImplementation("maven.modrinth:xaeros-minimap:$xaeros_minimap_fabric")
        modImplementation("maven.modrinth:xaeros-world-map:$xaeros_world_map_fabric")
    }

    // Use Modrinth version IDs because some VoxelMap version numbers collide with Forge uploads.
    modImplementation("maven.modrinth:voxelmap-updated:$voxelmap_fabric")

    // Mod Menu loads ServerWaypointModMenu only when it's installed, so it's needed only to compile.
    modCompileOnly("maven.modrinth:modmenu:$modmenu")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    inputs.property("id", mod_id)
    inputs.property("name", mod_name)
    inputs.property("description", mod_description)
    inputs.property("version", mod_version)
    inputs.property("java_version", targetJavaVersion)

    // Mixins this target doesn't compile (each class's `//? if` sets where it exists) must leave the config too.
    val uncompiledMixins = buildSet<String> {
        if (!project.hasProperty("voxelmap_fabric")) add("VoxelMapWorldIdMixin")
        if (stonecutter.eval(stonecutter.current.version, "<1.20.5")) add("CustomDataAccessor")
        addAll(listOf("CommandBoxMixin", "ParseContextMixin"))
        if (stonecutter.eval(stonecutter.current.version, "<1.21.6")) {
            add("DialogActionMixin")
            addAll(listOf("GuiItemRenderStateMixin", "GuiRendererItemAlphaMixin", "OversizedWaypointItemAlphaMixin"))
        }
        if (stonecutter.eval(stonecutter.current.version, ">1.21")) add("WaypointBlockItemAlphaMixin")
    }
    inputs.property("uncompiled_mixins", uncompiledMixins.sorted())
    filesMatching(listOf("*.mixins.json")) {
        filter { line: String ->
            if (line.trim().removeSurrounding("\"", "\",") in uncompiledMixins) "" else line
        }
        expand("java_version" to targetJavaVersion)
    }

    val mcVersionFabric: String by project
    inputs.property("minecraft_dependency", mcVersionFabric)
    filesMatching("fabric.mod.json") {
        expand(mapOf(
            "id" to mod_id,
            "name" to mod_name,
            "description" to mod_description,
            "version" to mod_version,
            "fabricloader_dependency" to ">=0.16.10",
            "minecraft_dependency" to mcVersionFabric,
            "java_version" to targetJavaVersion,
        ))
    }
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked"))
}

tasks.named("compileJava") {
    dependsOn("stonecutterGenerate")
}

tasks.named("processResources") {
    dependsOn("stonecutterGenerate")
}

tasks.shadowJar {
    relocate("com.southernstorm.noise", "_959.server_waypoint.internal.noisekk")
    dependencies {
        include(dependency("org.signal.forks:noise-java:.*"))
    }
    dependencies {
        include(project(":common"))
        include(project(":cross-server"))
        include(dependency("net.kyori:.*"))
        exclude("mappings/*")
    }
    archiveClassifier.set("dev-shadow")
}

// Sprite objects in chat exist from 1.21.9; older targets never read the sprite table.
if (stonecutter.eval(stonecutter.current.version, "<1.21.9")) {
    tasks.shadowJar {
        exclude("assets/server_waypoint/chat-sprites.json", "_959/server_waypoint/text/chat/VanillaChatSprites.class")
    }
}

tasks.remapJar {
    inputFile.set(tasks.shadowJar.flatMap { it.archiveFile })
    archiveClassifier.set("")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    dependsOn(tasks.shadowJar)
}

tasks.withType<Jar>().configureEach {
    from(rootProject.file("LICENSE")) {
        rename { "${it}_$mod_name" }
    }
    from(rootProject.file("THIRD_PARTY_NOTICES.md")) {
        into("META-INF")
    }
    from(rootProject.file("LICENSES/Apache-2.0.txt")) {
        into("META-INF/licenses")
    }
}

tasks.test {
    useJUnitPlatform()
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    from(tasks.remapJar.map { it.archiveFile })
    into(rootProject.layout.buildDirectory.file("libs/$mod_version"))
    dependsOn("build")
}

fun DependencyHandlerScope.addAdventureSerializerDependency() {
    val version = when (minecraft) {
        "1.20.1", "1.20.2" -> "4.14.0"
        "1.20.4" -> "4.16.0"
        "1.20.6", "1.21" -> "4.17.0"
        "1.21.3" -> "4.20.0"
        "1.21.5" -> "4.24.0"
        else -> if (stonecutter.eval(stonecutter.current.version, ">=1.21.6")) "4.25.0" else "4.16.0"
    }
    implementation("net.kyori:adventure-text-serializer-gson:$version")
}

apply(from = rootProject.file("gradle/noise-packaging.gradle.kts"))
