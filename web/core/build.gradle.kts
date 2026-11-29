import java.util.Base64
import org.jetbrains.kotlin.gradle.ExperimentalWasmDsl

plugins {
    kotlin("multiplatform")
}

val sharedSources = listOf(
    "com/longrange/dragcurve/engine/**",
    "com/longrange/dragcurve/model/**",
    "com/longrange/dragcurve/store/**",
    "com/longrange/dragcurve/exchange/**",
    "com/longrange/dragcurve/analysis/**",
    "com/longrange/dragcurve/ui/calc/Units.kt",
    "com/longrange/dragcurve/ui/calc/CalcLogic.kt",
    "com/longrange/dragcurve/sync/RemoteFile.kt",
    "com/longrange/dragcurve/sync/SyncEngine.kt",
    "com/longrange/dragcurve/sync/SyncFile.kt",
    "com/longrange/dragcurve/sync/SharedFileSync.kt",
)

val sharedTests = listOf(
    "com/longrange/dragcurve/engine/**",
    "com/longrange/dragcurve/analysis/**",
    "com/longrange/dragcurve/store/**",
    "com/longrange/dragcurve/sync/BarrelCleaningTest.kt",
    "com/longrange/dragcurve/sync/SharedFileSyncTest.kt",
    "com/longrange/dragcurve/sync/ShotCounterTest.kt",
    "com/longrange/dragcurve/sync/SyncEngineTest.kt",
    "com/longrange/dragcurve/sync/InMemoryRemoteFile.kt",
    "com/longrange/dragcurve/exchange/**",
    "com/longrange/dragcurve/NeutralText.kt",
)

val genTestResources by tasks.registering {
    val src = rootDir.resolve("../app/src/test/resources")
    val out = layout.buildDirectory.dir("generated/testResources/kotlin")
    inputs.dir(src).optional()
    outputs.dir(out)
    doLast {
        val nl = "\n"
        val sb = StringBuilder("package com.longrange.dragcurve.web$nl$nl/** Generated from app/src/test/resources by genTestResources. */${nl}object TestResources {$nl    val files: Map<String, String> = mapOf($nl")
        if (src.isDirectory) src.walkTopDown().filter { it.isFile && !it.invariantSeparatorsPath.contains("/private/") }.sortedBy { it.path }.forEach { f ->
            val rel = "/" + f.relativeTo(src).invariantSeparatorsPath
            val b64 = Base64.getEncoder().encodeToString(f.readBytes())
            sb.append("        \"").append(rel).append("\" to \"").append(b64).append("\",").append(nl)
        }
        sb.append("    )$nl}$nl")
        val dir = out.get().asFile.resolve("com/longrange/dragcurve/web").apply { mkdirs() }
        dir.resolve("TestResources.kt").writeText(sb.toString())
    }
}

kotlin {
    @OptIn(ExperimentalWasmDsl::class)
    wasmJs {
        nodejs()
    }
    sourceSets {
        val wasmJsMain by getting {
            kotlin.srcDir(rootDir.resolve("../app/src/main/java"))
            kotlin.include(sharedSources)
            kotlin.include("com/longrange/dragcurve/web/**", "java/**", "org/**", "com/longrange/dragcurve/**/WebShims*.kt",
                "com/longrange/dragcurve/ui/calc/WebOnly*.kt")
        }
        val wasmJsTest by getting {
            kotlin.srcDir(rootDir.resolve("../app/src/test/java"))
            kotlin.include(sharedTests)
            kotlin.srcDir(genTestResources)
            kotlin.include("org/**", "java/**", "com/longrange/dragcurve/web/**", "com/longrange/dragcurve/**/WebTestShims.kt")
            dependencies { implementation(kotlin("test")) }
        }
    }
}

tasks.matching { it.name == "wasmJsNodeTest" }.configureEach {
    (this as AbstractTestTask).ignoreFailures = true
    finalizedBy("checkSharedTests")
}

val checkSharedTests by tasks.registering {
    val results = layout.buildDirectory.dir("test-results/wasmJsNodeTest")
    doLast {
        val files = results.get().asFile.listFiles { f -> f.name.endsWith(".xml") }.orEmpty()
        var tests = 0
        var skipped = 0
        val real = ArrayList<String>()
        val case = Regex("""<testcase name="([^"]*)" classname="([^"]*)"[^>]*?(/>|>([\s\S]*?)</testcase>)""")
        for (f in files) for (m in case.findAll(f.readText())) {
            tests++
            val body = m.groupValues[4]
            if (!body.contains("<failure") && !body.contains("<error")) continue
            if (body.contains("ASSUMPTION")) skipped++ else real += "${m.groupValues[2]}.${m.groupValues[1]}"
        }
        logger.lifecycle("Shared tests on the web engine: ${tests - skipped - real.size} passed, $skipped skipped (private data), ${real.size} failed")
        if (tests == 0) throw GradleException("No test results found")
        if (real.isNotEmpty()) throw GradleException("Failing on the web engine:\n" + real.joinToString("\n"))
    }
}
