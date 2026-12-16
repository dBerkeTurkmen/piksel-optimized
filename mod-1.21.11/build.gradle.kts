// The server browser for the 1.21.11 Prism instance. 1.21.11 is obfuscated, so it needs the remapping Loom
// plugin and Mojang mappings, which cannot share a build with the 26.3 project. Version-independent classes
// come from ../mod; only the classes listed in versionSpecificSources live here.
plugins {
    id("net.fabricmc.fabric-loom-remap") version "1.20.2"
}

group = "com.pikselblok"
base.archivesName = "piksel-optimized"
version = "1.1.0+1.21.11"

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://repo.viaversion.com/")
}

val minecraftVersion = "1.21.11"

// Files of ../mod/src/main/java replaced by a 1.21.11 copy under src/main/java.
val versionSpecificSources = listOf(
    "com/pikselblok/pikseloptimized/VersionedScreens.java",
    "com/pikselblok/pikseloptimized/VersionedServerBrowserScreen.java",
    "com/pikselblok/pikseloptimized/ViaFabricPlusBridge.java",
    "com/pikselblok/pikseloptimized/mixin/OpenServerBrowserMixin.java",
    "com/pikselblok/pikseloptimized/mixin/WindowIconMixin.java",
)

// Copied into build/ rather than added with an exclude: a source set exclude would also drop our own copies.
val sharedSources = tasks.register<Sync>("syncSharedSources") {
    from("../mod/src/main/java") { exclude(versionSpecificSources) }
    into(layout.buildDirectory.dir("sharedSources"))
}

// The icons; fabric.mod.json and the mixin config differ (Java 21) and live here.
val sharedResources = tasks.register<Sync>("syncSharedResources") {
    from("../mod/src/main/resources") { include("assets/**", "piksel-optimized-servers.json") }
    into(layout.buildDirectory.dir("sharedResources"))
}

sourceSets {
    main {
        java.srcDir(sharedSources)
        resources.srcDir(sharedResources)
    }
    test {
        java.srcDir("../mod/src/test/java")
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    mappings(loom.officialMojangMappings())
    modImplementation("net.fabricmc:fabric-loader:0.20.1")
    // Optional at runtime, as in the 26.x build; 4.4.15 is the version in the 1.21.11 instances.
    modCompileOnly("com.viaversion:viafabricplus-api:4.4.15") { isTransitive = false }
    compileOnly("com.viaversion:viaversion-api:5.12.0") { isTransitive = false }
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

tasks.processResources {
    val modProperties = mapOf("version" to project.version.toString(), "minecraftVersion" to minecraftVersion)
    inputs.properties(modProperties)
    filesMatching("fabric.mod.json") { expand(modProperties) }
}
