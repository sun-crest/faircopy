dependencies {
    api(project(":modules:content"))
    implementation(libs.swagger.parser)
    implementation(libs.jackson3.databind)
    implementation(libs.jooq)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
