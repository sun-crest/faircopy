dependencies {
    implementation(project(":modules:project"))
    implementation(project(":modules:content"))
    implementation(project(":modules:spec"))
    implementation(project(":modules:attachment"))
    implementation(project(":modules:search"))

    testImplementation(libs.junit.jupiter)
    testImplementation(libs.archunit.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)
}
