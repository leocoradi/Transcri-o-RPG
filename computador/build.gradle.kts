import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
}

kotlin { jvmToolchain(21) }

dependencies {
    implementation(project(":compartilhado"))
    implementation(compose.desktop.currentOs)
}

compose.desktop.application {
    mainClass = "rolou.computador.MainKt"
    nativeDistributions {
        targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
        packageName = "Rolou"
        packageVersion = "1.0.0"
        description = "Grava, transcreve e resume sessões de RPG de mesa"
    }
}
