import org.jetbrains.compose.desktop.application.dsl.TargetFormat

plugins {
    kotlin("jvm")
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
}

kotlin { jvmToolchain(21) }

val icones = rootProject.file("marca/computador")
sourceSets.main { resources.srcDir(icones) }

dependencies {
    implementation(project(":compartilhado"))
    implementation(compose.desktop.currentOs)
    implementation(libs.onnxruntime)
}

// As bibliotecas nativas de fala vão dentro do app instalado, na pasta de recursos dele.
val nativosFala = tasks.register<Copy>("nativosFala") {
    dependsOn(":compartilhado:extraiNativos")
    from(project(":compartilhado").layout.buildDirectory.dir("fala/nativos"))
    into(layout.buildDirectory.dir("recursos/common"))
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(nativosFala) }

compose.desktop.application {
    mainClass = "rolou.computador.MainKt"
    jvmArgs("-Xmx1g", "-Djava.library.path=\$APPDIR/resources")
    // O Linux guarda a memória que o modelo de fala devolve: sem isto, cada sessão transcrita deixava uns 650 MB presos no app.
    // A opção só existe em parte das versões do Java 21; a primeira faz as outras ignorarem a segunda.
    jvmArgs("-XX:+IgnoreUnrecognizedVMOptions", "-XX:TrimNativeHeapInterval=5000")
    nativeDistributions {
        targetFormats(TargetFormat.Msi, TargetFormat.Dmg, TargetFormat.Deb)
        appResourcesRootDir = layout.buildDirectory.dir("recursos")
        // localedata: datas e números em português. security.auth: o cofre de senhas do Linux não abre sem ele.
        modules("java.net.http", "java.naming", "jdk.localedata", "jdk.security.auth", "jdk.unsupported")
        packageName = "Rolou"
        packageVersion = "1.0.0"
        description = "Grava, transcreve e resume sessões de RPG de mesa"
        windows { iconFile = File(icones, "rolou.ico"); menu = true; shortcut = true; upgradeUuid = "0f6e6a1c-6b0e-4f1e-9a53-0c1a4a3f7d52" }
        macOS {
            iconFile = File(icones, "rolou.icns")
            bundleID = "app.rolou.computador"
            infoPlist { extraKeysRawXml = "<key>NSMicrophoneUsageDescription</key><string>O Rolou grava o som da mesa.</string>" }
        }
        linux { iconFile = File(icones, "rolou.png"); menuGroup = "AudioVideo" }
    }
}
