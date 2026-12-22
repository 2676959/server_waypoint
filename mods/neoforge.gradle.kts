plugins {
    id("net.neoforged.moddev")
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
val targetJavaVersion = when {
    stonecutter.eval(stonecutter.current.version, ">=26") -> 25
    stonecutter.eval(stonecutter.current.version, ">=1.20.5") -> 21
    else -> 17
}
val mcVersionRange: String by project
val mod_id: String by project
val mod_name: String by project
val mod_description: String by project
val mod_version: String by project
val maven_group: String by project

evaluationDependsOn(":common")
val commonMainSourceSet = project(":common")
    .extensions
    .getByType(org.gradle.api.tasks.SourceSetContainer::class.java)
    .named("main")
evaluationDependsOn(":cross-server")
val crossServerMainSourceSet = project(":cross-server")
    .extensions
    .getByType(org.gradle.api.tasks.SourceSetContainer::class.java)
    .named("main")

group = maven_group

base {
    archivesName.set("$mod_id-$mod_version-$loader-mc$mcVersionRange")
}

val shadedDependencies by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val devRuntimeLibraries by configurations.creating {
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
        exclude("_959/server_waypoint/fabric")
        exclude("_959/server_waypoint/forge")
    }
    resources {
        exclude("fabric.mod.json")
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
    maven {
        name = "Xaero's Maven"
        url = uri("https://chocolateminecraft.com/maven")
        content {
            includeGroup("xaero.lib")
        }
    }
}

if (minecraft == "1.21.11") {
    val performanceProbe = sourceSets.create("performanceProbe") {
        java.setSrcDirs(listOf(rootProject.file("mods/src/performanceProbe/java")))
        resources.setSrcDirs(listOf(rootProject.file("mods/src/performanceProbe/resources/neoforge")))
        java.exclude("_959/server_waypoint/perf/mods/fabric")
        java.exclude("_959/server_waypoint/perf/mods/forge")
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
    tasks.register<Jar>("performanceProbeJar") {
        group = "verification"
        description = "Builds the test-only NeoForge performance probe."
        archiveBaseName.set("server-waypoint-performance-neoforge")
        archiveVersion.set("")
        archiveClassifier.set("probe")
        from(performanceProbe.output)
        from(probeContract.map { zipTree(it) })
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        dependsOn(tasks.named("performanceProbeClasses"))
    }
}

neoForge {
    val neoforge_loader: String by project
    version = neoforge_loader
    validateAccessTransformers = true
    accessTransformers.from(rootProject.file("mods/src/main/resources/META-INF/accesstransformer.cfg"))
    // Resolve the test classpath together with Minecraft's libraries, so the older Gson, SLF4J, Netty and
    // Brigadier that :common brings in are upgraded instead of shadowing Minecraft's on the test classpath.
    addModdingDependenciesTo(sourceSets.test.get())
    if (minecraft == "1.21.11") {
        addModdingDependenciesTo(sourceSets.getByName("performanceProbe"))
    }

    runs {
        configureEach {
            getAdditionalRuntimeClasspathConfiguration().extendsFrom(devRuntimeLibraries)
        }
        register("client") {
            client()
            gameDirectory = file("run")
        }
        register("server") {
            server()
            gameDirectory = file("run")
        }
    }

    mods {
        register(mod_id) {
            sourceSet(sourceSets["main"])
            sourceSet(commonMainSourceSet.get())
            sourceSet(crossServerMainSourceSet.get())
        }
    }
}

dependencies {
    implementation(project(":common")) {
        // NeoForm pins the game's Netty version strictly, including on the test classpath.
        exclude(group = "io.netty", module = "netty-buffer")
    }
    add(shadedDependencies.name, project(":common"))
    addAdventureSerializerDependency()

    val xaeros_minimap_neoforge: String by project
    val xaeros_world_map_neoforge: String by project
    if (project.hasProperty("xaerolib_neoforge")) {
        val xaerolibMinecraft = findProperty("xaerolib_neoforge_minecraft")?.toString() ?: minecraft
        val xaerolibDependency = "xaero.lib:xaerolib-neoforge-$xaerolibMinecraft:${property("xaerolib_neoforge")}"
        compileOnly(xaerolibDependency)
        runtimeOnly(xaerolibDependency)
    }

    if (minecraft == "1.21.2") {
        compileOnly("maven.modrinth:xaeros-minimap:$xaeros_minimap_neoforge")
        compileOnly("maven.modrinth:xaeros-world-map:$xaeros_world_map_neoforge")
    } else {
        compileOnly("maven.modrinth:xaeros-minimap:$xaeros_minimap_neoforge")
        compileOnly("maven.modrinth:xaeros-world-map:$xaeros_world_map_neoforge")
        runtimeOnly("maven.modrinth:xaeros-minimap:$xaeros_minimap_neoforge")
        runtimeOnly("maven.modrinth:xaeros-world-map:$xaeros_world_map_neoforge")
    }

    if (project.hasProperty("voxelmap_neoforge")) {
        val voxelmap_neoforge: String by project
        // Use Modrinth version IDs because VoxelMap version numbers can collide across loaders.
        compileOnly("maven.modrinth:voxelmap-updated:$voxelmap_neoforge")
        runtimeOnly("maven.modrinth:voxelmap-updated:$voxelmap_neoforge")
    }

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
    }

    if (stonecutter.eval(minecraft, "<1.20.5")) {
        doLast {
            val metaInf = destinationDir.resolve("META-INF")
            metaInf.resolve("neoforge.mods.toml")
                .copyTo(metaInf.resolve("mods.toml"), overwrite = true)
        }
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

tasks.matching { it.name == "createMinecraftArtifacts" }.configureEach {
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

tasks.test {
    useJUnitPlatform()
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
}

// Sprite objects in chat exist from 1.21.9; older targets never read the sprite table.
if (stonecutter.eval(stonecutter.current.version, "<1.21.9")) {
    tasks.shadowJar {
        exclude("assets/server_waypoint/chat-sprites.json", "_959/server_waypoint/text/chat/VanillaChatSprites.class")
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

fun DependencyHandlerScope.addAdventureSerializerDependency() {
    val version = when (minecraft) {
        "1.20.2" -> "4.14.0"
        "1.20.4" -> "4.16.0"
        "1.20.6", "1.21" -> "4.17.0"
        "1.21.3" -> "4.20.0"
        "1.21.5" -> "4.24.0"
        else -> if (stonecutter.eval(stonecutter.current.version, ">=1.21.6")) "4.25.0" else "4.16.0"
    }
    val dependencyNotation = "net.kyori:adventure-text-serializer-gson:$version"
    implementation(dependencyNotation)
    add(shadedDependencies.name, dependencyNotation)
    add(devRuntimeLibraries.name, dependencyNotation)
}

apply(from = rootProject.file("gradle/noise-packaging.gradle.kts"))
