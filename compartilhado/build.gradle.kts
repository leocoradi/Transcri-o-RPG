import javax.inject.Inject
import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    alias(libs.plugins.multiplatform)
    alias(libs.plugins.serialization)
    alias(libs.plugins.compose.compiler)
    alias(libs.plugins.compose)
    alias(libs.plugins.android.kmp)
}

interface Arquivos { @get:Inject val abre: ArchiveOperations }

// As classes Kotlin da biblioteca de fala vêm do pacote Android e servem também no computador.
val pacoteFala: Configuration by configurations.creating
val classesFala = tasks.register<Copy>("classesFala") {
    val abre = objects.newInstance<Arquivos>().abre
    from(pacoteFala.elements.map { abre.zipTree(it.single()) }) { include("classes.jar") }
    into(layout.buildDirectory.dir("fala"))
    rename { "sherpa-onnx-classes.jar" }
}
val jarFala = files(layout.buildDirectory.file("fala/sherpa-onnx-classes.jar")).builtBy(classesFala)

dependencies { pacoteFala("com.k2fsa:sherpa-onnx:${libs.versions.sherpa.get()}@aar") }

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
            }
        }
        val computadorTest by getting { dependencies { implementation(kotlin("test")) } }
    }
}

compose.resources {
    packageOfResClass = "rolou.recursos"
    publicResClass = true
}

// Biblioteca nativa de fala para o sistema em que o Gradle roda; o app empacotado leva a do sistema dele.
val sistemaFala = System.getProperty("os.name").lowercase().let { so ->
    val arm = System.getProperty("os.arch") in listOf("aarch64", "arm64")
    when {
        "win" in so && "darwin" !in so -> "win-" + if (arm) "arm64" else "x64"
        "mac" in so -> "osx-" + if (arm) "arm64" else "x86_64"
        else -> "linux-" + if (arm) "aarch64" else "x64"
    }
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
