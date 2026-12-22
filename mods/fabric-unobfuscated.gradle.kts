plugins {
    id("net.fabricmc.fabric-loom")
    id("com.gradleup.shadow")
    id("com.modrinth.minotaur")
    id("net.darkhax.curseforgegradle")
}

val minecraft = stonecutter.current.version
val loader = "fabric"
val targetJavaVersion = 25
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
    accessWidenerPath.set(rootProject.file("mods/src/main/resources/server_waypoint-official.accesswidener"))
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
    swaps["mouseScrolled_swap"] = "mouseScrolled($1, $2, $3, $4)"

    replacements.regex(usesTwentySixApi, "gui_graphics_26") { replace("\\bGuiGraphics\\b", "GuiGraphicsExtractor", "\\bGuiGraphicsExtractor\\b", "GuiGraphics") }
    replacements.string(usesTwentySixApi, "gui_render_state_26") { replace("net.minecraft.client.gui.render.state.GuiElementRenderState", "net.minecraft.client.renderer.state.gui.GuiElementRenderState") }
    replacements.string(usesResourceLocation, "resource_location_import") { replace("net.minecraft.resources.Identifier", "net.minecraft.resources.ResourceLocation") }
    replacements.string(usesTwentySixApi, "fabric_key_mapping_import_26") { replace("net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper", "net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper") }
    replacements.string(usesTwentySixApi, "fabric_key_mapping_call_26") { replace("KeyBindingHelper.registerKeyBinding", "KeyMappingHelper.registerKeyMapping") }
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

// Loom pins every org.lwjgl module to Maven Central (its "MavenCentralLWJGL" repository) when a Minecraft version
// lists no plain org.lwjgl:lwjgl:3.x library, as 26.2 does. Mojang's 2026-11-25 update of the 26.2 version manifest
// switched lwjgl-freetype to Mojang's own 3.4.1-mojang-2.15.0.3 build, which Maven Central doesn't have. While Loom
// pins LWJGL there, use the upstream release the Mojang build is based on.
configurations.configureEach {
    resolutionStrategy.dependencySubstitution.all {
        val module = requested as? org.gradle.api.artifacts.component.ModuleComponentSelector ?: return@all
        if (module.group == "org.lwjgl" && "-mojang" in module.version
            && project.repositories.findByName("MavenCentralLWJGL") != null) {
            useTarget("org.lwjgl:${module.module}:${module.version.substringBefore("-mojang")}",
                "Loom resolves LWJGL from Maven Central, which has no Mojang builds")
        }
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraft")

    implementation(project(":common"))
    addAdventureSerializerDependency()

    val fabric_api: String by project
    val fabric_loader: String by project
    val fabric_permissions_api: String by project
    val xaeros_minimap_fabric: String by project
    val xaeros_world_map_fabric: String by project
    val voxelmap_fabric: String by project
    val modmenu: String by project

    implementation("net.fabricmc:fabric-loader:$fabric_loader")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabric_api")
    implementation("me.lucko:fabric-permissions-api:$fabric_permissions_api") {
        exclude("net.fabricmc.fabric-api")
    }

    if (project.hasProperty("xaerolib_fabric")) {
        implementation("xaero.lib:xaerolib-fabric-$minecraft:${property("xaerolib_fabric")}") {
            exclude("net.fabricmc")
            exclude("net.fabricmc.fabric-api")
        }
    }

    implementation("maven.modrinth:xaeros-minimap:$xaeros_minimap_fabric")
    implementation("maven.modrinth:xaeros-world-map:$xaeros_world_map_fabric")

    // Use Modrinth version IDs because some VoxelMap version numbers collide with Forge uploads.
    implementation("maven.modrinth:voxelmap-updated:$voxelmap_fabric")

    // Mod Menu loads ServerWaypointModMenu only when it's installed, so it's needed only to compile.
    compileOnly("maven.modrinth:modmenu:$modmenu")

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
        filter { line: String ->
            if (line.trim() == "\"refmap\": \"server_waypoint-common.refmap.json\",") "" else line
        }
    }

    filesMatching("server_waypoint.accesswidener") {
        filter { line: String ->
            if (line == "accessWidener v2 named") "accessWidener v2 official" else line
        }
    }

    val fabric_loader: String by project
    val mcVersionFabric: String by project
    inputs.property("fabricloader_dependency", fabric_loader)
    inputs.property("minecraft_dependency", mcVersionFabric)
    filesMatching("fabric.mod.json") {
        expand(mapOf(
            "id" to mod_id,
            "name" to mod_name,
            "description" to mod_description,
            "version" to mod_version,
            "fabricloader_dependency" to ">=$fabric_loader",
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

tasks.jar {
    archiveClassifier.set("thin")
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
    archiveClassifier.set("")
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

fun DependencyHandlerScope.addAdventureSerializerDependency() {
    implementation("net.kyori:adventure-text-serializer-gson:4.25.0")
}

apply(from = rootProject.file("gradle/noise-packaging.gradle.kts"))
