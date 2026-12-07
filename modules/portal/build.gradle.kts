dependencies {
    api(project(":modules:project"))
    api(project(":modules:content"))
    api(project(":modules:spec"))
    api(project(":modules:attachment"))
    api(project(":modules:search"))

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
}
