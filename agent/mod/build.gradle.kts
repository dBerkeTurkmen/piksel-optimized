plugins {
    id("net.fabricmc.fabric-loom") version "1.20.2"
}

group = "com.pikselblok"

repositories {
    maven("https://maven.fabricmc.net/")
    maven("https://api.modrinth.com/maven") { content { includeGroup("maven.modrinth") } }
}

// Default 26.4 (the pack). Other 26.x versions build with -PminecraftVersion and -PfabricApiVersion, e.g. 26.3 and
// 0.169.0+26.3 for build lab cameras that join a 26.3 server.
val minecraftVersion = providers.gradleProperty("minecraftVersion").getOrElse("26.4")
val fabricApiVersion = providers.gradleProperty("fabricApiVersion").getOrElse("0.169.4+26.4")
version = "0.2.0+$minecraftVersion"

dependencies {
    minecraft("com.mojang:minecraft:$minecraftVersion")
    implementation("net.fabricmc:fabric-loader:0.20.1")
    implementation("net.fabricmc.fabric-api:fabric-api:$fabricApiVersion")
    // Only for the section-ready signals of ScreenshotSettle; the camera instances install Sodium at runtime.
    compileOnly("maven.modrinth:AANobbMI:mc26.3-0.9.4-fabric")
    // Optional at runtime: only the autopilot package touches it, behind isModLoaded("baritone"). API classes of the
    // private 26.4 port (github.com/dBerkeTurkmen/baritone-port, branch 26.4-port); upstream has no 26.4 build yet.
    compileOnly(files("libs/baritone-api-26.4-port.jar"))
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
    options.compilerArgs.addAll(listOf("-Xlint:all,-processing,-serial", "-Werror"))
}

tasks.processResources {
    val modProperties = mapOf("version" to project.version.toString(), "minecraftVersion" to minecraftVersion)
    inputs.properties(modProperties)
    filesMatching("fabric.mod.json") { expand(modProperties) }
}
