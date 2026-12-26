pluginManagement {
    repositories {
        google()
        gradlePluginPortal()
        mavenCentral()
    }
}
dependencyResolutionManagement {
    repositories {
        google()
        mavenCentral()
        // sherpa-onnx (vozes e fala no aparelho) só publica os binários aqui; os hashes estão em gradle/verification-metadata.xml
        fun sherpa(modulo: String, caminho: String) = ivy("https://huggingface.co/csukuangfj2/sherpa-onnx-libs/resolve/main") {
            patternLayout { artifact(caminho) }
            metadataSources { artifact() }
            content { includeModule("com.k2fsa", modulo) }
        }
        sherpa("sherpa-onnx", "android/aar/sherpa-onnx-[revision].[ext]")
        sherpa("sherpa-onnx-jni", "jni/[revision]/sherpa-onnx-v[revision]-[classifier]-jni.[ext]")
    }
}
rootProject.name = "rolou"
include(":compartilhado", ":android", ":computador", ":assetmanager")
