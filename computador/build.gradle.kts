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
}

// As bibliotecas nativas de fala e os textos das licenças vão dentro do app instalado, na pasta de recursos dele.
val recursosDoApp = tasks.register<Copy>("recursosDoApp") {
    dependsOn(":compartilhado:extraiNativos")
    from(project(":compartilhado").layout.buildDirectory.dir("fala/nativos"))
    from(rootProject.file("LICENCAS.md"))
    from(rootProject.file("licencas")) { into("licencas") }
    from(rootProject.file("marca/fontes/OFL.txt")) { into("marca/fontes") }
    into(layout.buildDirectory.dir("recursos/common"))
}
tasks.matching { it.name == "prepareAppResources" }.configureEach { dependsOn(recursosDoApp) }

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
        // accessibility: sem ele o leitor de tela do Windows não lê o app, e o app nem abre para quem já usa um com Java.
        modules("java.net.http", "java.naming", "jdk.accessibility", "jdk.localedata", "jdk.security.auth", "jdk.unsupported")
        packageName = "Rolou"
        packageVersion = "0.2.0"
        description = "Grava, transcreve e resume sessões de RPG de mesa"
        windows { iconFile = File(icones, "rolou.ico"); menu = true; shortcut = true; upgradeUuid = "0f6e6a1c-6b0e-4f1e-9a53-0c1a4a3f7d52" }
        macOS {
            iconFile = File(icones, "rolou.icns")
            packageVersion = "1.0.0" // O macOS só aceita a partir de 1.
            bundleID = "app.rolou.computador"
            infoPlist { extraKeysRawXml = "<key>NSMicrophoneUsageDescription</key><string>O Rolou grava o som da mesa.</string>" }
        }
        linux { iconFile = File(icones, "rolou.png"); menuGroup = "AudioVideo" }
    }
}
