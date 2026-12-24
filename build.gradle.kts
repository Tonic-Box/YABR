plugins {
    id("com.github.johnrengelman.shadow") version "8.1.1" apply false
}

subprojects {
    apply(plugin = "java-library")

    group = "com.tonic"
    version = "1.0.1"

    repositories {
        mavenCentral()
    }

    configure<JavaPluginExtension> {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(11))
        }
    }
}

evaluationDependsOnChildren()

// The modules the published artifact aggregates; tests and examples stay out of the public docsite.
val docSiteModules = listOf("core", "bytecode", "renamer", "ssa", "source", "analyses", "execution", "query")

fun docSiteRepoUrl(): String? = try {
    val process = ProcessBuilder("git", "remote", "get-url", "origin").start()
    val url = process.inputStream.bufferedReader().readText().trim()
    if (process.waitFor() == 0 && url.isNotEmpty()) {
        url.removeSuffix(".git").replace(Regex("^git@([^:]+):"), "https://$1/")
    } else {
        null
    }
} catch (ignored: Exception) {
    null
}

fun docSiteLinksBar(template: File, projectName: String): String {
    val repoUrl = docSiteRepoUrl()
    return template.readText(Charsets.UTF_8)
        .lines()
        .filterNot { repoUrl == null && it.contains("@REPO_URL@") }
        .joinToString("\n")
        .replace("@REPO_URL@", repoUrl ?: "")
        .replace("@PROJECT_NAME@", projectName)
        .trim()
}

tasks.register<Javadoc>("docSite") {
    group = "documentation"
    description = "Generates the public API docsite into docs/"

    val apiProjects = docSiteModules.map { project(":$it") }
    apiProjects.forEach { dependsOn("${it.path}:compileJava") }

    val mainSourceSets = apiProjects.map { it.the<SourceSetContainer>()["main"] }
    setSource(mainSourceSets.map { it.allJava })
    classpath = files(mainSourceSets.map { it.output.classesDirs }, mainSourceSets.map { it.compileClasspath })

    setDestinationDir(file("docs"))
    outputs.upToDateWhen { false }

    (options as StandardJavadocDocletOptions).apply {
        memberLevel = JavadocMemberLevel.PUBLIC
        windowTitle = "YABR"
        docTitle = "YABR ${project(":core").version}"
        encoding = "UTF-8"
        charSet = "UTF-8"
        overview = file("doc-assets/overview.html").path
        links("https://docs.oracle.com/en/java/javase/11/docs/api/")

        // Grouped by module. Patterns are exact prefixes rather than one com.tonic.yabr.analysis* catch-all,
        // because six modules share that prefix and javadoc would fold them into a single group.
        group("Class Files", "com.tonic.yabr.parser*", "com.tonic.yabr.type", "com.tonic.yabr.util", "com.tonic.yabr.exception")
        group("Bytecode", "com.tonic.yabr.analysis", "com.tonic.yabr.analysis.common", "com.tonic.yabr.analysis.frame",
            "com.tonic.yabr.analysis.instruction", "com.tonic.yabr.analysis.visitor", "com.tonic.yabr.builder")
        group("SSA IR", "com.tonic.yabr.analysis.ssa*")
        group("Decompiler", "com.tonic.yabr.analysis.source*")
        group("Analyses", "com.tonic.yabr.analysis.callgraph", "com.tonic.yabr.analysis.cpg*",
            "com.tonic.yabr.analysis.dataflow", "com.tonic.yabr.analysis.dependency", "com.tonic.yabr.analysis.fingerprint*",
            "com.tonic.yabr.analysis.graph*", "com.tonic.yabr.analysis.pattern", "com.tonic.yabr.analysis.pdg*",
            "com.tonic.yabr.analysis.similarity", "com.tonic.yabr.analysis.typeinference", "com.tonic.yabr.analysis.xref")
        group("Execution", "com.tonic.yabr.analysis.absexec", "com.tonic.yabr.analysis.execution*",
            "com.tonic.yabr.analysis.instrumentation*", "com.tonic.yabr.analysis.simulation*", "com.tonic.yabr.analysis.verifier*")
        group("Query", "com.tonic.yabr.analysis.query*")
        group("Renaming", "com.tonic.yabr.renamer*")
    }

    doFirst {
        delete("docs")
    }

    doLast {
        val docsDir = file("docs")
        copy {
            from("doc-assets/javadoc-dark.css")
            into(docsDir)
        }

        val linksBar = docSiteLinksBar(file("doc-assets/links-bar.html"), rootProject.name.lowercase())
        val barInjection = "<script type=\"text/javascript\">if (window == top) document.documentElement.className += \" withSiteBar\";</script>\n$linksBar"
        val bodyTag = Regex("<body[^>]*>")

        docsDir.walkTopDown().filter { it.isFile && it.extension == "html" }.forEach { page ->
            var content = page.readText(Charsets.UTF_8)
            if (content.contains("</head>") && !content.contains("javadoc-dark.css")) {
                val depth = generateSequence(page.parentFile) { it.parentFile }
                    .takeWhile { it != docsDir }
                    .count()
                val href = "../".repeat(depth) + "javadoc-dark.css"
                content = content.replace("</head>", "<link rel=\"stylesheet\" type=\"text/css\" href=\"$href\">\n</head>")
            }
            if (!content.contains("class=\"siteBar\"")) {
                content = bodyTag.replaceFirst(content, "$0\n" + Regex.escapeReplacement(barInjection))
            }
            page.writeText(content, Charsets.UTF_8)
        }
    }
}
