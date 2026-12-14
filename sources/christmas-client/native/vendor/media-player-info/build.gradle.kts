plugins {
    alias(libs.plugins.kotlin)
    alias(libs.plugins.kotlinx.serialization)
}

group = "dev.redstones.mediaplayerinfo"
version = "0.1.0"

repositories {
    mavenCentral()
}

dependencies {
    implementation(libs.kotlinx.serialization.core)
    implementation(libs.bundles.dbus)
}

java {
    withSourcesJar()
}

kotlin {
    jvmToolchain(17)
}
