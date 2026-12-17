// The agent client for the 1.21.11 Prism instances. 1.21.11 is obfuscated, so it needs the remapping Loom plugin
// and Mojang mappings, which cannot share a build with the 26.3 project. Everything comes from ../agent-client
// except the classes listed in versionSpecificSources, whose 1.21.11 copies live under src/main/java.
plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.20.2"
}

group = "com.pikselblok"
base.archivesName = "piksel-agent"
version = "0.3.0+1.21.11"

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
    // Baritone publishes no Maven artifacts, only GitHub release assets.
    ivy("https://github.com/cabaletta/baritone/releases/download") {
        patternLayout { artifact("v[revision]/[artifact]-[revision].[ext]") }
        metadataSources { artifact() }
        content { includeGroup("cabaletta") }
    }
}

val minecraftVersion = "1.21.11"

val versionSpecificSources = listOf(
    "com/pikselblok/pikselagent/version/GameVersionBridge.java",
    "com/pikselblok/pikselagent/screen/mixin/HudAccessor.java",
    "com/pikselblok/pikselagent/camera/mixin/CameraWindowMixin.java",
    "com/pikselblok/pikselagent/session/WorldCreationVersionBridge.java",
    "com/pikselblok/pikselagent/input/InputVersionBridge.java",
    "com/pikselblok/pikselagent/sound/SoundVersionBridge.java",
)

// Copied into build/ rather than added with an exclude: a source set exclude would also drop our own copies.
val sharedSources = tasks.register<Sync>("syncSharedSources") {
    from("../mod/src/main/java") { exclude(versionSpecificSources) }
    into(layout.buildDirectory.dir("sharedSources"))
}

sourceSets {
    main {
        java.srcDir(sharedSources)
        resources.srcDir("../mod/src/main/resources")
    }
    test {
        java.srcDir("../mod/src/test/java")
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:0.20.1")
    modImplementation("net.fabricmc.fabric-api:fabric-api:0.141.7+1.21.11")
    // Only for the section-ready signals of ScreenshotSettle; same Sodium as the 1.21.11 Prism instances.
    modCompileOnly("maven.modrinth:AANobbMI:mc1.21.11-0.8.15-fabric")
    // Optional at runtime: only code behind isModLoaded("baritone") touches it. v1.17.0 is the 1.21.11 release.
    modCompileOnly("cabaletta:baritone-api-fabric:1.17.0@jar")
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(21)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 21
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial,-classfile", "-Werror"))
}

// The shared resources target Java 25 (26.3); 1.21.11 instances run Java 21.
tasks.processResources {
    val modProperties = mapOf("version" to project.version.toString(), "minecraftVersion" to minecraftVersion)
    inputs.properties(modProperties)
    filesMatching("fabric.mod.json") {
        expand(modProperties)
        filter { line -> line.replace("\"java\": \">=25\"", "\"java\": \">=21\"") }
    }
    filesMatching("*.mixins.json") {
        filter { line -> line.replace("JAVA_25", "JAVA_21") }
    }
}
