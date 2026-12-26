import javax.inject.Inject
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.kmp)
    alias(libs.plugins.android.lint)
}

interface Arquivos { @get:Inject val abre: ArchiveOperations }

// As classes Kotlin da biblioteca de fala vêm do pacote Android e servem também no computador.
val pacoteFala: Configuration by configurations.creating
val classesFala = tasks.register<Copy>("classesFala") {
    val abre = objects.newInstance<Arquivos>().abre
    from(pacoteFala.elements.map { abre.zipTree(it.single()) }) { include("classes.jar") }
    into(layout.buildDirectory.dir("fala/classes"))
    rename { "sherpa-onnx-classes.jar" }
}
val jarFala = files(layout.buildDirectory.file("fala/classes/sherpa-onnx-classes.jar")).builtBy(classesFala)

dependencies { pacoteFala("com.k2fsa:sherpa-onnx:${libs.versions.sherpa.get()}@aar") }

// O instalador é gerado em cada sistema e leva só as bibliotecas nativas dele.
val arm = System.getProperty("os.arch") in listOf("aarch64", "arm64")
val (sistemaFala, sistemaFfmpeg) = System.getProperty("os.name").lowercase().let { so ->
    when {
        so.startsWith("win") -> (if (arm) "win-arm64" else "win-x64") to "windows-x86_64"
        "mac" in so -> if (arm) "osx-arm64" to "macosx-arm64" else "osx-x86_64" to "macosx-x86_64"
        else -> if (arm) "linux-aarch64" to "linux-arm64" else "linux-x64" to "linux-x86_64"
    }
}

kotlin {
    android {
        namespace = "rolou.compartilhado"
        compileSdk { version = release(37) { minorApiLevel = 2 } }
        minSdk = 26
        androidResources.enable = true
        compilerOptions { jvmTarget = JvmTarget.JVM_17 }
    }
    jvm("computador") { compilerOptions { jvmTarget = JvmTarget.JVM_17 } }

    sourceSets {
        commonMain.dependencies {
            api(libs.compose.runtime)
            api(libs.compose.foundation)
            api(libs.compose.material3)
            implementation(libs.compose.resources)
            implementation(libs.compose.backhandler)
            implementation(libs.serialization.json)
            api(libs.coroutines.core)
        }
        // Os dois alvos rodam na JVM: arquivos, rede e biblioteca de fala são os mesmos.
        val jvmComumMain by creating {
            dependsOn(commonMain.get())
            dependencies {
                compileOnly(jarFala)
                compileOnly(libs.onnxruntime)
            }
        }
        androidMain {
            dependsOn(jvmComumMain)
            dependencies {
                implementation("com.k2fsa:sherpa-onnx:${libs.versions.sherpa.get()}@aar")
                implementation(libs.onnxruntime.android)
                implementation(libs.coroutines.android)
                implementation(libs.activity.compose)
            }
        }
        val computadorMain by getting {
            dependsOn(jvmComumMain)
            dependencies {
                implementation(jarFala)
                implementation(project(":assetmanager"))
                implementation(libs.onnxruntime)
                implementation(libs.coroutines.swing)
                // O Java só abre WAV; o ffmpeg lê o que sai de qualquer celular.
                implementation(libs.ffmpeg)
                runtimeOnly("org.bytedeco:ffmpeg:${libs.versions.ffmpeg.get()}:$sistemaFfmpeg")
                runtimeOnly("org.bytedeco:javacpp:${libs.versions.javacpp.get()}:$sistemaFfmpeg")
                implementation(libs.java.keyring)
            }
        }
        val computadorTest by getting {
            dependencies {
                implementation(kotlin("test"))
                implementation(libs.compose.ui.test)
                implementation(compose.desktop.currentOs)
            }
        }
    }
}

compose.resources {
    packageOfResClass = "rolou.recursos"
    publicResClass = true
}

val nativosFala: Configuration by configurations.creating
dependencies { nativosFala("com.k2fsa:sherpa-onnx-jni:${libs.versions.sherpa.get()}:$sistemaFala@tar.bz2") }
val pastaNativos = layout.buildDirectory.dir("fala/nativos")
val extraiNativos = tasks.register<Copy>("extraiNativos") {
    val abre = objects.newInstance<Arquivos>().abre
    from(nativosFala.elements.map { abre.tarTree(abre.bzip2(it.single())) }) { include("*/lib/*") }
    eachFile { path = name }
    includeEmptyDirs = false
    into(pastaNativos)
}
tasks.withType<Test>().configureEach {
    dependsOn(extraiNativos)
    jvmArgs("-Djava.library.path=${pastaNativos.get().asFile}")
}

// ./gradlew :compartilhado:medir --args="<pasta dos modelos> <pasta de saída> <motor> <áudio.wav>..."
tasks.register<JavaExec>("medir") {
    dependsOn(extraiNativos)
    val testes = kotlin.jvm("computador").compilations["test"]
    classpath(testes.output.allOutputs, testes.runtimeDependencyFiles)
    mainClass = "rolou.MedirKt"
    jvmArgs("-Xmx1g", "-Djava.library.path=${pastaNativos.get().asFile}")
}
