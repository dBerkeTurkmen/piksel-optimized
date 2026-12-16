plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

group = "com.pikselblok"

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://repo.viaversion.com/")
}

// Default 26.4 (the pack); other 26.x versions build with -PminecraftVersion and -PfabricApiVersion.
val minecraftVersion = providers.gradleProperty("minecraftVersion").getOrElse("26.4")
val fabricApiVersion = providers.gradleProperty("fabricApiVersion").getOrElse("0.169.4+26.4")
version = "1.1.0+$minecraftVersion"

// Classes whose API differs on an older 26.x release live under versions/<release>/java and replace the same
// file of src/main/java. An older release also takes the copies of every newer listed release it has no copy
// of itself (26.2 uses 26.3's copy unless versions/26.2 has one), since most API changes landed only once.
// Copied into build/ rather than excluded: a source set exclude would also drop the replacement.
val overlayReleases = listOf("26.1.2", "26.2", "26.3")
val overlayIndex = overlayReleases.indexOf(minecraftVersion)
val overlayDirectories = (if (overlayIndex < 0) emptyList() else overlayReleases.drop(overlayIndex))
    .map { file("versions/$it/java") }
    .filter { it.isDirectory }
if (overlayDirectories.isNotEmpty()) {
    val overlaySources = tasks.register<Sync>("syncOverlaySources") {
        duplicatesStrategy = DuplicatesStrategy.EXCLUDE
        // First copy wins, so the oldest matching release comes first and src/main/java last.
        overlayDirectories.forEach { from(it) }
        from("src/main/java")
        into(layout.buildDirectory.dir("overlaySources"))
    }
    sourceSets.main {
        java.setSrcDirs(listOf(overlaySources))
    }
}

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:0.20.1")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    // Optional at runtime: only ViaFabricPlusBridge touches these, behind FabricLoader.isModLoaded("viafabricplus").
    // 26.1.2 has only ViaFabricPlus 4.5, whose API lacks ViaFabricPlus.api(); its bridge copy needs that API.
    val viaFabricPlusApiVersion = if (minecraftVersion == "26.1.2") "4.5.6" else "5.2.0"
    compileOnly("com.viaversion:viafabricplus-api:$viaFabricPlusApiVersion") { isTransitive = false }
    compileOnly("com.viaversion:viaversion-api:5.13.0") { isTransitive = false }
    testImplementation(platform("org.junit:junit-bom:6.1.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.test {
    useJUnitPlatform()
}

java {
    toolchain.languageVersion = JavaLanguageVersion.of(25)
}

tasks.withType<JavaCompile>().configureEach {
    options.release = 25
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial,-classfile", "-Werror"))
}

tasks.processResources {
    val modProperties = mapOf("version" to project.version.toString(), "minecraftVersion" to minecraftVersion)
    inputs.properties(modProperties)
    filesMatching("fabric.mod.json") { expand(modProperties) }
}
