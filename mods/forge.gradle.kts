import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import net.minecraftforge.gradle.shadow.net.minecraftforge.gradleutils.shared.ToolsExtension
import net.minecraftforge.renamer.gradle.shadow.net.minecraftforge.srgutils.IMappingFile
import org.gradle.jvm.tasks.Jar
import java.nio.file.Files
import java.nio.file.StandardCopyOption
import java.util.zip.GZIPInputStream

plugins {
    id("java")
    id("net.minecraftforge.renamer")
    id("net.minecraftforge.gradle")
    id("net.minecraftforge.jarjar")
    id("com.gradleup.shadow")
    id("com.modrinth.minotaur")
    id("net.darkhax.curseforgegradle")
}

val minecraftVersion = stonecutter.current.version
val loader = "forge"
val targetJavaVersion = when {
    stonecutter.eval(minecraftVersion, ">=26") -> 25
    stonecutter.eval(minecraftVersion, ">=1.20.5") -> 21
    else -> 17
}

val mcVersionRange: String by project
val mod_id: String by project
val mod_name: String by project
val mod_description: String by project
val mod_version: String by project
val maven_group: String by project
val forge_loader: String by project
val mixinConfig = "server_waypoint-common.mixins.json"
val voxelMapMixinConfig = "server_waypoint-voxelmap.mixins.json"
// VoxelMap-Updated publishes Forge builds only for some Minecraft versions; a pinned build enables the integration.
val voxelmapSupported = project.hasProperty("voxelmap_forge")
val mixinConfigs = if (voxelmapSupported) listOf(mixinConfig, voxelMapMixinConfig) else listOf(mixinConfig)
val mixinRefmap = "server_waypoint-common.refmap.json"
val needsSrgReobf = stonecutter.eval(minecraftVersion, "<1.20.6")

// JarJar replays its input task's CopySpec. Feed it an already-relocated archive, not
// Shadow's raw inputs, or it reintroduces original Noise classes and unrelocated callers.
val shadedJarInput = tasks.register<Jar>("shadedJar") {
    archiveClassifier.set("jarjar-input")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
    from(tasks.named<ShadowJar>("shadowJar").flatMap { it.archiveFile }.map { zipTree(it.asFile) })
}
jarJar.register("jarJar", shadedJarInput)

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
version = mod_version

base {
    archivesName.set("$mod_id-$mod_version-$loader-mc$mcVersionRange")
}

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
    }
    sourceCompatibility = JavaVersion.toVersion(targetJavaVersion)
    targetCompatibility = JavaVersion.toVersion(targetJavaVersion)
}

extensions.configure<ToolsExtension>("fgtools") {
    configure("slimelauncher") {
        getJavaLauncher().set(javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
        })
    }
}

extensions.configure<net.minecraftforge.renamer.gradle.shadow.net.minecraftforge.gradleutils.shared.ToolsExtension>("renamerTools") {
    configure("classes") {
        getJavaLauncher().set(javaToolchains.launcherFor {
            languageVersion.set(JavaLanguageVersion.of(targetJavaVersion))
        })
    }
}

val shadedDependencies by configurations.creating {
    isCanBeConsumed = false
    isCanBeResolved = true
}

val generatedMixinMappings = layout.buildDirectory.file("tmp/compileJava/${mixinRefmap.removeSuffix(".refmap.json")}-mixins.tsrg")
val mergedReobfMappings = layout.buildDirectory.file("mixin/combined-official-to-srg.tsrg")
val unpackedMixinMappings = layout.buildDirectory.file("mixin/official-to-srg.tsrg")
val unpackMixinMappings = if (needsSrgReobf) {
    val mixinMappingsArchive = providers.provider {
        rootProject.fileTree(".gradle/mavenizer/repo/net/minecraft/mappings_official") {
            include("$minecraftVersion-*/mappings_official-$minecraftVersion-*-map2srg.tsrg.gz")
        }.singleFile
    }

    tasks.register("unpackMixinMappings") {
        inputs.file(mixinMappingsArchive)
        outputs.file(unpackedMixinMappings)

        doLast {
            val output = unpackedMixinMappings.get().asFile
            output.parentFile.mkdirs()
            GZIPInputStream(mixinMappingsArchive.get().inputStream()).use { input ->
                Files.copy(input, output.toPath(), StandardCopyOption.REPLACE_EXISTING)
            }
        }
    }
} else {
    null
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
        exclude("_959/server_waypoint/neoforge")
    }
    resources {
        srcDir("src/generated/resources")
        exclude("fabric.mod.json")
        exclude("META-INF/neoforge.mods.toml")
        exclude("server_waypoint-official.accesswidener")
        if (!voxelmapSupported) {
            exclude(voxelMapMixinConfig)
        }
    }
}

sourceSets.configureEach {
    val outputDir = layout.buildDirectory.dir("sourceSets/$name")
    output.setResourcesDir(outputDir.get().asFile)
    java.destinationDirectory.set(outputDir)
}

if (minecraftVersion == "1.21.11") {
    val performanceProbe = sourceSets.create("performanceProbe") {
        java.setSrcDirs(listOf(rootProject.file("mods/src/performanceProbe/java")))
        resources.setSrcDirs(listOf(rootProject.file("mods/src/performanceProbe/resources/forge")))
        java.exclude("_959/server_waypoint/perf/mods/fabric")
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
    tasks.register<Jar>("performanceProbeJar") {
        group = "verification"
        description = "Builds the test-only Forge performance probe."
        archiveBaseName.set("server-waypoint-performance-forge")
        archiveVersion.set("")
        archiveClassifier.set("probe")
        from(performanceProbe.output)
        from(probeContract.map { zipTree(it) })
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        dependsOn(tasks.named("performanceProbeClasses"))
    }
}

repositories {
    clear()
    maven("https://libraries.minecraft.net") {
        name = "MinecraftLibraries"
    }
    mavenCentral()
    maven("https://repo.spongepowered.org/repository/maven-public/")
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
    maven("https://maven.minecraftforge.net/")
    maven {
        name = "Xaero's Maven"
        url = uri("https://chocolateminecraft.com/maven")
        content {
            includeGroup("xaero.lib")
        }
    }
}

val minecraftExtension = extensions.getByType<net.minecraftforge.gradle.MinecraftExtensionForProject>()

minecraft {
    mappings("official", minecraftVersion)
    accessTransformer = files(rootProject.file("mods/src/main/resources/META-INF/accesstransformer.cfg"))

    if (stonecutter.eval(minecraftVersion, ">=1.20.6")) {
        javaClass.methods
            .singleOrNull { it.name == "setReobf" && it.parameterTypes.contentEquals(arrayOf(Boolean::class.javaPrimitiveType)) }
            ?.invoke(this, false)
    }

    runs {
        configureEach {
            workingDir.set(project.layout.projectDirectory.dir("run"))
            systemProperty("forge.logging.markers", "REGISTRIES")
            systemProperty("forge.logging.console.level", "debug")
            mixinConfigs.forEach { args("-mixin.config=$it") }
            mods {
                create(mod_id) {
                    source(sourceSets.main.get())
                    source(commonMainSourceSet.get())
                    source(crossServerMainSourceSet.get())
                }
            }
        }

        create("client") {
            systemProperty("forge.enabledGameTestNamespaces", mod_id)
        }

        create("server") {
            systemProperty("forge.enabledGameTestNamespaces", mod_id)
            args("--nogui")
        }

        create("gameTestServer") {
            systemProperty("forge.enabledGameTestNamespaces", mod_id)
        }

        create("data") {
            workingDir.set(project.layout.projectDirectory.dir("run-data"))
            args(
                "--mod", mod_id,
                "--all",
                "--output", file("src/generated/resources/"),
                "--existing", file("src/main/resources/")
            )
        }
    }
}

// Forge's dev launcher loads each library jar on a run's classpath as its own module, and common and
// cross-server share packages. The runs get one merged jar in their place, named like common's own jar so
// the launcher sees the same single module as before the split.
val devSharedModulesJar = tasks.register<Zip>("devSharedModulesJar") {
    archiveFileName.set("common.jar")
    destinationDirectory.set(layout.buildDirectory.dir("devlibs"))
    from(commonMainSourceSet.get().output, crossServerMainSourceSet.get().output)
}
tasks.withType<JavaExec>().matching { it.name.startsWith("run") }.configureEach {
    dependsOn(devSharedModulesJar)
    val separateJars = listOf(":common", ":cross-server").map { path ->
        project(path).tasks.named<Jar>("jar").flatMap { it.archiveFile }
    }
    doFirst {
        val replaced = separateJars.map { it.get().asFile }.toSet()
        classpath = classpath.filter { it !in replaced } + files(devSharedModulesJar)
    }
}

minecraftExtension.mavenizer(repositories)

dependencies {
    implementation(minecraftExtension.dependency("net.minecraftforge:forge:$minecraftVersion-$forge_loader").asProvider())
    annotationProcessor("org.spongepowered:mixin:0.8.5:processor")
    val mixinExtrasVersion = "0.5.4"
    compileOnly("io.github.llamalad7:mixinextras-common:$mixinExtrasVersion")
    annotationProcessor("io.github.llamalad7:mixinextras-common:$mixinExtrasVersion")
    // Plain JUnit cannot load the common classes nested inside mixinextras-forge's JarJar archive.
    testRuntimeOnly("io.github.llamalad7:mixinextras-common:$mixinExtrasVersion")
    // Forge 1.21.11+ bundles mixinextras-forge 0.5.3 itself; older Forge does not provide MixinExtras, so it must be embedded.
    if (!stonecutter.eval(minecraftVersion, ">=1.21.11")) {
        implementation("io.github.llamalad7:mixinextras-forge:$mixinExtrasVersion")
        val mixinExtrasForge = requireNotNull(
            add("jarJar", "io.github.llamalad7:mixinextras-forge:$mixinExtrasVersion")
        )
        jarJar.configure(mixinExtrasForge) {
            setRange("[$mixinExtrasVersion,)")
        }
    }

    implementation(project(":common"))
    add(shadedDependencies.name, project(":common"))
    addAdventureSerializerDependency()

    val xaeros_minimap_forge: String by project
    val xaeros_world_map_forge: String by project
    if (project.hasProperty("xaerolib_forge")) {
        val xaerolibMinecraft = findProperty("xaerolib_forge_minecraft")?.toString() ?: minecraftVersion
        val xaerolibDependency = "xaero.lib:xaerolib-forge-$xaerolibMinecraft:${property("xaerolib_forge")}"
        compileOnly(xaerolibDependency)
        // Xaero's Minimap 25.3+ links its session class against XaeroLib, so tests that load it need the library.
        // XaeroLib's runtime metadata names a newer Forge build, which would replace this target's Forge there.
        testRuntimeOnly(xaerolibDependency) {
            exclude("net.minecraftforge")
        }
    }
    compileOnly("maven.modrinth:xaeros-minimap:$xaeros_minimap_forge")
    compileOnly("maven.modrinth:xaeros-world-map:$xaeros_world_map_forge")
    testImplementation("maven.modrinth:xaeros-minimap:$xaeros_minimap_forge")
    testImplementation("maven.modrinth:xaeros-world-map:$xaeros_world_map_forge")

    if (project.hasProperty("voxelmap_forge")) {
        val voxelmap_forge: String by project
        // Use Modrinth version IDs because VoxelMap version numbers can collide across loaders.
        compileOnly("maven.modrinth:voxelmap-updated:$voxelmap_forge")
        runtimeOnly("maven.modrinth:voxelmap-updated:$voxelmap_forge")
        testImplementation("maven.modrinth:voxelmap-updated:$voxelmap_forge")
    }

    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    val mcVersionForge: String by project
    val loaderVersion: String by project
    val replaceProperties = mapOf(
        "id" to mod_id,
        "name" to mod_name,
        "description" to mod_description,
        "version" to mod_version,
        "java_version" to targetJavaVersion,
        "minecraft_dependency" to mcVersionForge,
        "forge_dependency" to loaderVersion,
        "voxelmap" to voxelmapSupported,
    )

    inputs.properties(replaceProperties)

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

    filesMatching("META-INF/mods.toml") {
        expand(replaceProperties)
    }
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release.set(targetJavaVersion)
    if (name == "compileJava") {
        val mixinCompilerArgs = mutableListOf(
            "-Xlint:deprecation",
            "-Xlint:unchecked",
            "-AoutRefMapFile=${layout.buildDirectory.file("sourceSets/main/$mixinRefmap").get().asFile.absolutePath}",
            "-AMSG_NO_OBFDATA_FOR_TARGET=warning",
        )
        // Forge 26.4 runs Mixin 0.8.7 with interface injectors enabled. The
        // annotation processor still rejects the ParseContext factory hooks.
        if (stonecutter.eval(minecraftVersion, ">=26.4")) {
            mixinCompilerArgs.add("-AMSG_INJECTOR_IN_INTERFACE=warning")
        }
        if (needsSrgReobf) {
            dependsOn(unpackMixinMappings!!)
            outputs.file(generatedMixinMappings)
            mixinCompilerArgs.addAll(listOf(
                "-AreobfTsrgFile=${unpackedMixinMappings.get().asFile.absolutePath}",
                "-AoutTsrgFile=${generatedMixinMappings.get().asFile.absolutePath}",
                "-AmappingTypes=tsrg",
                "-AdefaultObfuscationEnv=searge",
            ))
        }
        options.compilerArgs.addAll(mixinCompilerArgs)
    }
}

tasks.named("compileJava") {
    dependsOn("stonecutterGenerate")
}

tasks.named("processResources") {
    dependsOn("stonecutterGenerate")
}

tasks.withType<Jar>().configureEach {
    archiveVersion.set("")
    manifest {
        attributes(mapOf(
            "Specification-Title" to mod_id,
            "Specification-Vendor" to "2676959",
            "Specification-Version" to "1",
            "Implementation-Title" to mod_name,
            "Implementation-Version" to mod_version,
            "Implementation-Vendor" to "2676959",
            "MixinConfigs" to mixinConfigs.joinToString(","),
        ))
    }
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

tasks.jar {
    archiveClassifier.set("thin")
}

val shadowJarTask = tasks.named<ShadowJar>("shadowJar")
shadowJarTask.configure {
    relocate("com.southernstorm.noise", "_959.server_waypoint.internal.noisekk")
    dependencies {
        include(dependency("org.signal.forks:noise-java:.*"))
    }
    configurations = listOf(shadedDependencies)
    // Keep a distinct classifier on every version so the shadedJarJar output never collides with this archive.
    archiveClassifier.set("shadow")
    addMultiReleaseAttribute.set(false)
    exclude("META-INF/*.DSA", "META-INF/*.RSA", "META-INF/*.SF", "META-INF/MANIFEST.MF", "mappings/**")
    dependencies {
        include(project(":common"))
        include(project(":cross-server"))
        include(dependency("net.kyori:.*"))
    }
}

// Sprite objects in chat exist from 1.21.9; older targets never read the sprite table.
if (stonecutter.eval(stonecutter.current.version, "<1.21.9")) {
    shadowJarTask.configure {
        exclude("assets/server_waypoint/chat-sprites.json", "_959/server_waypoint/text/chat/VanillaChatSprites.class")
    }
}

val jarJarTask = tasks.named<Jar>("shadedJarJar") {
    archiveClassifier.set(if (needsSrgReobf) "dev-jarjar" else "")
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

// Shadow members belong to mixin classes, so the vanilla mappings alone cannot rename them.
val mergeMixinMappings = if (needsSrgReobf) {
    tasks.register("mergeMixinMappings") {
        dependsOn(unpackMixinMappings!!, tasks.named("compileJava"))
        inputs.files(unpackedMixinMappings, generatedMixinMappings)
        outputs.file(mergedReobfMappings)
        doLast {
            IMappingFile.load(unpackedMixinMappings.get().asFile)
                .merge(IMappingFile.load(generatedMixinMappings.get().asFile))
                .write(mergedReobfMappings.get().asFile.toPath(), IMappingFile.Format.TSRG2, false)
        }
    }
} else {
    null
}

val reobfShadowJar = if (needsSrgReobf) {
    extensions
        .getByType(net.minecraftforge.renamer.gradle.RenamerExtension::class.java)
        .classes("reobfShadowJar", jarJarTask) {
            archiveClassifier.set("")
            output.set(layout.buildDirectory.file("libs/${base.archivesName.get()}.jar"))
            dependsOn(mergeMixinMappings!!)
            setMappings(files(mergedReobfMappings))
        }
} else {
    null
}

tasks.assemble {
    dependsOn(reobfShadowJar ?: jarJarTask)
}

artifacts {
    archives(reobfShadowJar ?: jarJarTask)
}

tasks.test {
    systemProperty("server_waypoint.test.forge_loader", forge_loader)
    useJUnitPlatform()
}

tasks.register<Copy>("buildAndCollect") {
    group = "build"
    from(if (reobfShadowJar != null) reobfShadowJar.map { it.output } else jarJarTask.map { it.archiveFile })
    into(rootProject.layout.buildDirectory.file("libs/$mod_version"))
    dependsOn("build")
}

fun DependencyHandlerScope.addAdventureSerializerDependency() {
    val version = when (minecraftVersion) {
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
}

apply(from = rootProject.file("gradle/noise-packaging.gradle.kts"))
