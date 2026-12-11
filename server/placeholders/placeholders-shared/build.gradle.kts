plugins {
    id("simplecloud.base-conventions")
}

dependencies {
    compileOnly(libs.simplecloud.api)
    compileOnly(libs.slf4j.api)
    implementation(libs.caffeine)

    testImplementation(libs.simplecloud.api.testing)
    testImplementation(libs.slf4j.api)
}
