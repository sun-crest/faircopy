dependencies {
    api(project(":modules:content"))
    implementation(libs.swagger.parser)
    implementation(libs.jooq)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
