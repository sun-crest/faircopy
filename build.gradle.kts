import org.gradle.api.artifacts.ProjectDependency
import org.gradle.api.plugins.JavaPluginExtension

plugins {
    alias(libs.plugins.spotless)
}

subprojects {
    if (path == ":modules" || path == ":apps") {
        return@subprojects
    }

    apply(plugin = "java-library")

    group = "faircopy"
    version = "0.1.0"

    extensions.configure<JavaPluginExtension> {
        toolchain {
            languageVersion.set(JavaLanguageVersion.of(25))
        }
    }

    tasks.withType<JavaCompile>().configureEach {
        options.compilerArgs.add("-Xlint:deprecation")
    }

    tasks.withType<Test>().configureEach {
        useJUnitPlatform()
    }

    if (path != ":modules:spec") {
        configurations.matching { it.name == "compileClasspath" || it.name == "testCompileClasspath" }.configureEach {
            exclude(group = "com.fasterxml.jackson.core", module = "jackson-databind")
            exclude(group = "com.fasterxml.jackson.core", module = "jackson-core")
            exclude(group = "com.fasterxml.jackson.dataformat")
            exclude(group = "com.fasterxml.jackson.datatype")
            exclude(group = "com.fasterxml.jackson.module")
        }
    }
}

val domainModules = listOf(
    ":modules:identity",
    ":modules:org",
    ":modules:project",
    ":modules:content",
    ":modules:spec",
    ":modules:search",
    ":modules:attachment",
    ":modules:audit",
    ":modules:operator",
    ":modules:portal",
)

val moduleEdges = mapOf(
    ":modules:identity" to emptySet(),
    ":modules:org" to setOf(":modules:identity"),
    ":modules:project" to setOf(":modules:org"),
    ":modules:content" to setOf(":modules:project"),
    ":modules:spec" to setOf(":modules:content"),
    ":modules:search" to setOf(":modules:content", ":modules:spec"),
    ":modules:attachment" to setOf(":modules:org", ":modules:content"),
    ":modules:audit" to setOf(":modules:org"),
    ":modules:operator" to setOf(":modules:org", ":modules:project"),
    ":modules:portal" to setOf(
        ":modules:project",
        ":modules:content",
        ":modules:spec",
        ":modules:attachment",
        ":modules:search",
    ),
)

spotless {
    java {
        val sourceRoots = listOf(
            "modules/identity/src",
            "modules/org/src",
            "modules/project/src",
            "modules/content/src",
            "modules/spec/src",
            "modules/search/src",
            "modules/attachment/src",
            "modules/audit/src",
            "modules/operator/src",
            "modules/portal/src",
            "apps/server/src",
        )
        target(sourceRoots.map { fileTree(rootDir.resolve(it)) { include("**/*.java") } })
        googleJavaFormat(libs.versions.googleJavaFormat.get())
    }
}

tasks.register("verifyModuleEdges") {
    group = "verification"
    description = "领域模块只按架构文档的方向依赖。"
    doLast {
        moduleEdges.forEach { (projectPath, expected) ->
            val actual = projectDependencies(projectPath)
            if (actual != expected) {
                throw GradleException("$projectPath 的模块依赖是 $actual，架构要求 $expected")
            }
        }
        val server = projectDependencies(":apps:server")
        val missing = domainModules.filter { it !in server }
        if (missing.isNotEmpty()) {
            throw GradleException("API 与 worker 共用的 JAR 缺少领域模块: $missing")
        }
    }
}

tasks.register("verifySourceBoundaries") {
    group = "verification"
    description = "领域模块不引用 Spring。Jackson 2 与 swagger-parser 只出现在规格导入端口。"
    doLast {
        val violations = mutableListOf<String>()
        fileTree(rootDir) {
            include("modules/**/*.java", "apps/**/*.java")
            exclude("**/build/**")
        }.forEach { file ->
            val text = file.readText()
            val path = file.relativeTo(rootDir).path
            if (path.startsWith("modules/") && text.contains(Regex("""import\s+org\.springframework"""))) {
                violations += "$path 引用了 Spring"
            }
            val specImport = path.startsWith("modules/spec/src/main/java/faircopy/spec/importport/")
            val usesJackson2 = text.contains(Regex("""import\s+com\.fasterxml\.jackson"""))
            val usesSwagger = text.contains(Regex("""import\s+io\.swagger\."""))
            if (!specImport && (usesJackson2 || usesSwagger)) {
                violations += "$path 使用了 Jackson 2 或 swagger-parser"
            }
        }
        if (violations.isNotEmpty()) {
            throw GradleException(violations.joinToString("\n"))
        }
    }
}

tasks.named("check") {
    val projectsWithSources = subprojects.filter { it.path != ":modules" && it.path != ":apps" }
    dependsOn(projectsWithSources.map { "${it.path}:check" })
    dependsOn("verifyModuleEdges", "verifySourceBoundaries", "spotlessCheck")
}

fun projectDependencies(projectPath: String): Set<String> {
    val target = project(projectPath)
    return listOf("api", "implementation")
        .mapNotNull { target.configurations.findByName(it) }
        .flatMap { configuration ->
            configuration.dependencies.filterIsInstance<ProjectDependency>().map { it.path }
        }
        .toSet()
}
