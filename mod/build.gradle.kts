import com.github.jengelman.gradle.plugins.shadow.tasks.ShadowJar
import java.util.zip.ZipFile

plugins {
    alias(libs.plugins.moddev)
    alias(libs.plugins.shadow)
}

val neoForgeVersion = providers.gradleProperty("neoforge_version").get()
val neoForgeRange = providers.gradleProperty("neoforge_range").get()
val minecraftVersion = providers.gradleProperty("minecraft_version").get()
val minecraftRange = providers.gradleProperty("minecraft_range").get()

neoForge {
    version = neoForgeVersion
    mods {
        create("stevesmcp") {
            sourceSet(sourceSets.main.get())
        }
    }
    runs {
        create("server") {
            server()
            programArguments.add("--nogui")
        }
        create("gameTestServer") {
            type = "gameTestServer"
            systemProperty("neoforge.enabledGameTestNamespaces", "stevesmcp")
        }
    }
}

// Everything in `shade` is packed into the mod jar and relocated, so it cannot clash with
// another mod or with libraries the game ships.
val shade = configurations.create("shade") {
    listOf("org.junit", "org.junit.jupiter", "org.junit.platform", "org.junit.vintage",
        "org.opentest4j", "org.apiguardian", "org.jspecify").forEach { exclude(group = it) }
}

// Mods needed only in dev runs (server, gameTestServer): on the runtime classpath, never in the published jar.
// Integration scripts under mod/integrations/ add to it. (Same setup as the NeoForge MDK.)
// localRuntime: dev runs get exactly the mods listed in mod/integrations/*.gradle.kts, not what their POMs drag in
// (MineColonies' POM names JEI builds that are on no repository we use). Exclusions on the configuration itself
// hold when runtimeClasspath resolves it transitively; isTransitive alone does not.
val localRuntime = configurations.create("localRuntime") {
    isTransitive = false
    exclude(group = "mezz.jei")
}
configurations.named("runtimeClasspath") { exclude(group = "mezz.jei") }
configurations.named("runtimeClasspath") { extendsFrom(localRuntime) }

dependencies {
    // core and everything it brings (MCP SDK, Jackson, Jetty, ...). The game provides SLF4J.
    shade(project(":core")) {
        exclude(group = "org.slf4j", module = "slf4j-api")
    }
    // Minecraft pins its own SLF4J, so core's must not take part in resolution.
    implementation(project(":core")) {
        exclude(group = "org.slf4j", module = "slf4j-api")
    }
    // Dev runs (server, gameTestServer) load the mod from its class folder, not from the shaded jar, so core and
    // its libraries must be put on the run's classpath explicitly.
    "additionalRuntimeClasspath"(project(":core")) {
        exclude(group = "org.slf4j", module = "slf4j-api")
    }
}

// Each optional integration adds its repositories and compileOnly/localRuntime dependencies in its own file
// under mod/integrations/ (see the README there), so this file does not change when a group is added.
fileTree("integrations") { include("*.gradle.kts") }.files.sortedBy { it.name }.forEach { script ->
    apply(from = script)
}

tasks.processResources {
    val values = mapOf(
        "version" to project.version,
        "neoforge_range" to neoForgeRange,
        "minecraft_range" to minecraftRange,
    )
    inputs.properties(values)
    filesMatching("META-INF/neoforge.mods.toml") {
        expand(values)
    }
}

val relocationRoot = "dev.ccc.stevesmcp.shadow"

tasks.named<ShadowJar>("shadowJar") {
    configurations = listOf(shade)
    archiveBaseName.set("steves-mcp")
    archiveVersion.set("${project.version}+$minecraftVersion")
    archiveClassifier.set("")
    // Service files with the same name exist in several libraries and must be merged.
    duplicatesStrategy = DuplicatesStrategy.INCLUDE
    mergeServiceFiles()
    listOf(
        "io.modelcontextprotocol", "tools.jackson", "com.fasterxml.jackson", "com.networknt",
        "org.eclipse.jetty", "jakarta.servlet", "reactor", "org.reactivestreams",
        "org.yaml", "org.snakeyaml", "com.ethlo", "io.micrometer",
    ).forEach { relocate(it, "$relocationRoot.$it") }
    // Ship relocated base classes only: versioned entries may retain their original package.
    exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "module-info.class", "META-INF/versions/**")
}

val shadedArchive = tasks.named<ShadowJar>("shadowJar").flatMap { it.archiveFile }
val verifyShadedPackages = tasks.register("verifyShadedPackages") {
    inputs.file(shadedArchive)
    doLast {
        val packagePath = "dev/ccc/stevesmcp/"
        val packageName = "dev.ccc.stevesmcp."
        val servicesPath = "META-INF/services/"
        ZipFile(shadedArchive.get().asFile).use { jar ->
            val bad = jar.entries().asSequence().filterNot { it.isDirectory }.filter { entry ->
                val name = entry.name
                when {
                    name.endsWith(".class") -> !name.startsWith(packagePath)
                    name.startsWith(servicesPath) -> !name.removePrefix(servicesPath).startsWith(packageName) ||
                        jar.getInputStream(entry).bufferedReader().useLines { lines ->
                            lines.map { it.substringBefore('#').trim() }
                                .any { it.isNotEmpty() && !it.startsWith(packageName) }
                        }
                    else -> false // Manifest, licenses, and other non-code resources.
                }
            }.map { it.name }.toList().sorted()
            check(bad.isEmpty()) { "Unexpected unrelocated entries in shaded mod jar:\n${bad.joinToString("\n")}" }
        }
    }
}

tasks.build {
    dependsOn(verifyShadedPackages)
}

// The plain jar is not loadable (its dependencies are missing); only the shaded one is.
tasks.jar {
    archiveClassifier.set("dev")
}

tasks.assemble {
    dependsOn(tasks.named("shadowJar"))
}
