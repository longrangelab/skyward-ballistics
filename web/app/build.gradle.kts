import java.security.MessageDigest
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    kotlin("multiplatform")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.compose")
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        outputModuleName.set("skyward")
        browser {
            commonWebpackConfig { outputFileName = "skyward.js" }
        }
        binaries.executable()
    }
    sourceSets {
        val wasmJsMain by getting {
            dependencies {
                implementation(project(":core"))
                implementation(compose.runtime)
                implementation(compose.foundation)
                implementation(compose.material3)
                implementation(compose.ui)
            }
        }
    }
}

val webSite by tasks.registering {
    dependsOn("wasmJsBrowserDistribution")
    val dist = layout.buildDirectory.dir("dist/wasmJs/productionExecutable")
    val site = layout.buildDirectory.dir("site")
    inputs.dir(dist)
    outputs.dir(site)
    doLast {
        val from = dist.get().asFile
        val to = site.get().asFile
        to.deleteRecursively()
        from.copyRecursively(to)
        to.walkTopDown().filter { it.isFile && (it.name.endsWith(".map") || it.name.endsWith(".LICENSE.txt")) }.forEach { it.delete() }
        val files = to.walkTopDown().filter { it.isFile && it.name != "sw.js" }.map { it.relativeTo(to).invariantSeparatorsPath }.sorted().toList()
        val md = MessageDigest.getInstance("SHA-256")
        files.forEach { md.update(it.toByteArray()); md.update(to.resolve(it).readBytes()) }
        val version = md.digest().take(6).joinToString("") { "%02x".format(it) }
        val sw = to.resolve("sw.js")
        val list = (listOf("./") + files).joinToString(", ") { "\"$it\"" }
        sw.writeText(sw.readText()
            .replace(Regex("""const VERSION = "[^"]*";"""), "const VERSION = \"$version\";")
            .replace(Regex("""const FILES = \[[^\]]*\];"""), "const FILES = [$list];"))
        logger.lifecycle("Site in ${to.path}: ${files.size} files, version $version")
    }
}
