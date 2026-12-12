import java.time.Instant
import java.util.Properties

plugins {
    java
}

group = "com.cuffcl"
version = "1.1.0"

val paperApiVersion = "1.21.11-R0.1-SNAPSHOT"

java {
    toolchain {
        languageVersion = JavaLanguageVersion.of(21)
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.extendedclip.com/releases/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:$paperApiVersion")
    compileOnly("me.clip:placeholderapi:2.12.3")

    testImplementation("io.papermc.paper:paper-api:$paperApiVersion")
    testImplementation("org.mockbukkit.mockbukkit:mockbukkit-v1.21:4.116.3")
    testImplementation(platform("org.junit:junit-bom:6.0.3"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.53.4.0")
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 21
    // deprecation and unchecked warnings fail the build: they are fixed or explicitly suppressed with a reason
    options.compilerArgs.addAll(listOf("-Xlint:deprecation", "-Xlint:unchecked", "-Werror"))
}

// build-info.properties: commit, commit time and bundled pack id, shown by /minigame version and on startup,
// so a tester can prove which build a server runs
val buildInfo = tasks.register("buildInfo") {
    val out = layout.buildDirectory.dir("generated/buildinfo")
    val packId = file("resourcepack/pack-id.json")
    inputs.files(packId).optional()
    outputs.dir(out)
    outputs.upToDateWhen { false }
    doLast {
        fun git(vararg args: String): String = try {
            val proc = ProcessBuilder(listOf("git") + args).directory(projectDir).redirectErrorStream(true).start()
            val text = proc.inputStream.bufferedReader().readText().trim()
            if (proc.waitFor() == 0) text else "unknown"
        } catch (e: Exception) { "unknown" }
        val dirty = git("status", "--porcelain", "--untracked-files=no").let { it != "unknown" && it.isNotEmpty() }
        val pack = if (packId.exists()) packId.readText() else ""
        fun field(name: String) = Regex(""""$name"\s*:\s*"([^"]+)"""").find(pack)?.groupValues?.get(1) ?: "unknown"
        val props = Properties()
        props["version"] = project.version.toString()
        props["commit"] = git("rev-parse", "--short=7", "HEAD")
        props["commit.full"] = git("rev-parse", "HEAD")
        props["dirty"] = dirty.toString()
        // the commit's time in UTC, not the clock: the same commit always builds the same jar, and the jar
        // does not reveal the time zone of the machine that built it
        props["built"] = git("show", "-s", "--format=%ct", "HEAD").toLongOrNull()
            ?.let { Instant.ofEpochSecond(it).toString() } ?: "unknown"
        props["pack.content"] = field("content")
        props["pack.zip.sha1"] = field("zip_sha1")
        val dir = out.get().asFile
        dir.mkdirs()
        // written by hand: Properties.store would add a date comment in the local time zone
        File(dir, "build-info.properties").writeText(
            props.entries.sortedBy { it.key.toString() }.joinToString("\n", postfix = "\n") { "${it.key}=${it.value}" }
        )
    }
}

tasks.processResources {
    dependsOn(buildInfo)
    from(buildInfo)
    val props = mapOf("version" to project.version)
    inputs.properties(props)
    filesMatching("plugin.yml") {
        expand(props)
    }
    // lengths of the bundled pack's sounds (written by resourcepack/build_pack.py)
    from("resourcepack/sound-index.json") {
        rename { "pack-sound-index.json" }
    }
}

tasks.test {
    useJUnitPlatform()
    maxHeapSize = "1536m"
    testLogging {
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.jar {
    archiveFileName = "Arcade-${project.version}.jar"
    manifest {
        // Only the public API is used (no server internals), so Paper can skip remapping on load.
        attributes("paperweight-mappings-namespace" to "mojang")
    }
}
