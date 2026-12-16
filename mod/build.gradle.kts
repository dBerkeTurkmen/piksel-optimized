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

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:0.20.1")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    // Optional at runtime: only ViaFabricPlusBridge touches these, behind FabricLoader.isModLoaded("viafabricplus").
    compileOnly("com.viaversion:viafabricplus-api:5.2.0") { isTransitive = false }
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
