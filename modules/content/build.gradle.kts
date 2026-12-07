dependencies {
    api(project(":modules:project"))
    implementation(libs.jooq)

    testImplementation(libs.junit.jupiter)
    testRuntimeOnly(libs.junit.platform.launcher)
}
