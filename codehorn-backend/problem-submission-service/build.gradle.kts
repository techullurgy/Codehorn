plugins {
    alias(libs.plugins.kotlinJvmPlugin)
    alias(libs.plugins.springPlugin)
    alias(libs.plugins.springBootPlugin)
    alias(libs.plugins.springDependencyManagementPlugin)
}

dependencies {
    implementation(project(":common"))
    implementation(libs.spring.boot.starter.webmvc)
    implementation(libs.kotlin.reflect)
    implementation(libs.jackson.module.kotlin)
    testImplementation(libs.spring.boot.starter.webmvc.test)
    testImplementation(libs.kotlin.test.junit5)
    testRuntimeOnly(libs.junit.platform.launcher)

    implementation(libs.spring.boot.starter.actuator)

    implementation(platform(libs.spring.cloud.bom))
    implementation(libs.spring.cloud.starter.consul.discovery)

    // End-to-end wiring test: runs the real contest and daily-challenge services in-process.
    testImplementation(project(":contest-service"))
    testImplementation(project(":daily-challenge-service"))
}
