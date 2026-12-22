plugins {
    id("java-library")
    id("net.neoforged.gradle.userdev")
    id("com.gradleup.shadow")
    id("com.modrinth.minotaur")
    id("net.darkhax.curseforgegradle")
}

val minecraft = stonecutter.current.version
val loader = "neoforge"
// VoxelMap-Updated publishes NeoForge builds only for some Minecraft versions; a pinned build enables the integration.
val voxelmapSupported = project.hasProperty("voxelmap_neoforge")
// Optional NeoForge version range for targets whose code needs a later build of their NeoForge line.
val neoforgeVersionForge = findProperty("neoforgeVersionForge")?.toString().orEmpty()
val targetJavaVersion = 17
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

val shadedDependencies by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

stonecutter {
    constants.match(loader, "fabric", "neoforge", "forge")
    constants.put("voxelmap", voxelmapSupported)
    val usesTwentySixApi = eval(current.version, ">=26")
    val usesResourceLocation = eval(current.version, "<1.21.11")

    swaps["render_widget_method_swap"] = if (usesTwentySixApi) "extractWidgetRenderState" else "renderWidget"
    swaps["render_method_swap"] = if (usesTwentySixApi) "extractRenderState" else "render"
    swaps["payload_s2c_registry_swap"] = if (usesTwentySixApi) "clientboundPlay" else "playS2C"
    swaps["payload_c2s_registry_swap"] = if (usesTwentySixApi) "serverboundPlay" else "playC2S"
    val resourceLocationType = if (usesResourceLocation) "ResourceLocation" else "Identifier"
    swaps["resource_location_type_swap"] = resourceLocationType
    swaps["dimension_argument_type_swap"] = if (eval(current.version, ">=26.4")) "ResourceKey<Level>" else resourceLocationType
    swaps["mouseScrolled_swap"] = "mouseScrolled($1, $2, $3, $4)"

    replacements.regex(usesTwentySixApi, "gui_graphics_26") { replace("\\bGuiGraphics\\b", "GuiGraphicsExtractor", "\\bGuiGraphicsExtractor\\b", "GuiGraphics") }
    replacements.string(usesTwentySixApi, "gui_render_state_26") { replace("net.minecraft.client.gui.render.state.GuiElementRenderState", "net.minecraft.client.renderer.state.gui.GuiElementRenderState") }
    replacements.string(usesResourceLocation, "resource_location_import") { replace("net.minecraft.resources.Identifier", "net.minecraft.resources.ResourceLocation") }
    replacements.string(usesTwentySixApi, "fabric_key_mapping_import_26") { replace("net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper", "net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper") }
    replacements.string(usesTwentySixApi, "fabric_key_mapping_call_26") { replace("KeyBindingHelper.registerKeyBinding", "KeyMappingHelper.registerKeyMapping") }
}

sourceSets.main {
    java {
        exclude("_959/server_waypoint/fabric")
        exclude("_959/server_waypoint/forge")
    }
    resources {
        exclude("fabric.mod.json")
        // The legacy metadata is generated from the expanded modern descriptor in
        // processResources; excluding it here keeps the unexpanded copy out of the jar.
        exclude("META-INF/mods.toml")
        exclude("pack.mcmeta")
        exclude("server_waypoint-official.accesswidener")
        if (!voxelmapSupported) {
            exclude("server_waypoint-voxelmap.mixins.json")
        }
    }
}

sourceSets.test {
    compileClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().compileClasspath
    runtimeClasspath += sourceSets.main.get().runtimeClasspath
}

repositories {
    mavenCentral()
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
}

dependencies {
    val neoforge_loader: String by project
    compileOnly("net.neoforged:neoforge:$neoforge_loader")
    implementation(project(":common"))
    add(shadedDependencies.name, project(":common"))

    val adventureSerializer = "net.kyori:adventure-text-serializer-gson:4.14.0"
    implementation(adventureSerializer)
    add(shadedDependencies.name, adventureSerializer)

    val xaeros_minimap_neoforge: String by project
    val xaeros_world_map_neoforge: String by project
    compileOnly("maven.modrinth:xaeros-minimap:$xaeros_minimap_neoforge")
    compileOnly("maven.modrinth:xaeros-world-map:$xaeros_world_map_neoforge")
    runtimeOnly("maven.modrinth:xaeros-minimap:$xaeros_minimap_neoforge")
    runtimeOnly("maven.modrinth:xaeros-world-map:$xaeros_world_map_neoforge")

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

runs {
    configureEach {
        workingDirectory = file("run")
    }
    register("client")
    register("server")
}

tasks.processResources {
    inputs.property("id", mod_id)
    inputs.property("name", mod_name)
    inputs.property("description", mod_description)
    inputs.property("version", mod_version)
    inputs.property("java_version", targetJavaVersion)
    val resourcePackFormat = 18
    inputs.property("resource_pack_format", resourcePackFormat)

    // Mixins this target doesn't compile (each class's `//? if` sets where it exists) must leave the config too.
    val uncompiledMixins = buildSet<String> {
        if (!voxelmapSupported) add("VoxelMapWorldIdMixin")
        if (stonecutter.eval(stonecutter.current.version, "<1.20.5")) add("CustomDataAccessor")
        if (stonecutter.eval(stonecutter.current.version, "<26.4")) addAll(listOf("CommandBoxMixin", "ParseContextMixin"))
        if (stonecutter.eval(stonecutter.current.version, "<1.21.6")) {
            add("DialogActionMixin")
            addAll(listOf("GuiItemRenderStateMixin", "GuiRendererItemAlphaMixin", "OversizedWaypointItemAlphaMixin"))
        }
        add("WaypointBlockItemAlphaMixin") // Fabric-only
    }
    inputs.property("uncompiled_mixins", uncompiledMixins.sorted())
    filesMatching(listOf("*.mixins.json")) {
        filter { line: String ->
            if (line.trim().removeSurrounding("\"", "\",") in uncompiledMixins) "" else line
        }
        expand("java_version" to targetJavaVersion)
    }

    val mcVersionForge: String by project
    inputs.property("minecraft_dependency", mcVersionForge)
    inputs.property("neoforge_dependency", neoforgeVersionForge)
    inputs.property("voxelmap", voxelmapSupported)
    filesMatching("META-INF/neoforge.mods.toml") {
        expand(mapOf(
            "id" to mod_id,
            "name" to mod_name,
            "description" to mod_description,
            "version" to mod_version,
            "minecraft_dependency" to mcVersionForge,
            "neoforge_dependency" to neoforgeVersionForge,
            "voxelmap" to voxelmapSupported,
        ))
    }

    doLast {
        destinationDir.resolve("assets/server_waypoint/icon.png")
            .copyTo(destinationDir.resolve("server_waypoint.png"), overwrite = true)

        destinationDir.resolve("pack.mcmeta").writeText("""
            {
              "pack": {
                "pack_format": $resourcePackFormat,
                "description": "$mod_name resources"
              }
            }
        """.trimIndent() + "\n")

        val metaInf = destinationDir.resolve("META-INF")
        val legacyMetadata = metaInf.resolve("neoforge.mods.toml").readText()
            .replace(Regex("""type\s*=\s*"required""""), "mandatory=true")
            .replace(Regex("""type\s*=\s*"optional""""), "mandatory=false")
        metaInf.resolve("mods.toml").writeText(legacyMetadata)
        metaInf.resolve("neoforge.mods.toml").delete()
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

tasks.test {
    useJUnitPlatform()
}

tasks.named("compileJava") {
    dependsOn("stonecutterGenerate")
}

tasks.named("processResources") {
    dependsOn("stonecutterGenerate")
}

tasks.jar {
    archiveClassifier.set("thin")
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

tasks.shadowJar {
    relocate("com.southernstorm.noise", "_959.server_waypoint.internal.noisekk")
    // Avoid split packages with mods that load their own Adventure modules.
    relocate("net.kyori", "_959.server_waypoint.internal.kyori")
    mergeServiceFiles()
    dependencies {
        include(dependency("org.signal.forks:noise-java:.*"))
    }
    configurations = listOf(shadedDependencies)
    addMultiReleaseAttribute.set(false)
    dependencies {
        include(project(":common"))
        include(project(":cross-server"))
        include(dependency("net.kyori:.*"))
        exclude("mappings/*")
    }
    archiveClassifier.set("")
    // Sprite objects in chat exist from 1.21.9; older targets never read the sprite table.
    exclude("assets/server_waypoint/chat-sprites.json", "_959/server_waypoint/text/chat/VanillaChatSprites.class")
}

val prepareRunMods by tasks.registering(Copy::class) {
    group = "runs"
    from(tasks.shadowJar.map { it.archiveFile })
    into(layout.projectDirectory.dir("run/mods"))
    dependsOn(tasks.shadowJar)
}

tasks.configureEach {
    if (name == "runClient" || name == "runServer") {
        dependsOn(prepareRunMods)
    }
}

tasks.assemble {
    dependsOn(tasks.shadowJar)
}

artifacts {
    archives(tasks.shadowJar)
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    from(tasks.shadowJar.map { it.archiveFile })
    into(rootProject.layout.buildDirectory.file("libs/$mod_version"))
    dependsOn("build")
}

apply(from = rootProject.file("gradle/noise-packaging.gradle.kts"))
