dependencies {
    implementation(project(":modules:content"))
    implementation(libs.swagger.parser)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
