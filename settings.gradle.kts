pluginManagement {
    repositories {
        google()
        mavenCentral()
        gradlePluginPortal()
        maven("https://jitpack.io") // PDF Viewer ke liye
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        google()
        mavenCentral()
        maven("https://jitpack.io") // jitpack required
    }
}

rootProject.name = "StudyPoint"
include(":app")

// CI diagnosis v5: print real failure cause chain as annotations.
// Remove once build is green.
println("::notice::DIAG settings evaluated")
gradle.buildFinished {
    val f = failure
    if (f == null) {
        println("::notice::DIAG buildFinished SUCCESS")
    } else {
        var cause: Throwable? = f
        var depth = 0
        while (cause != null && depth < 8) {
            val msg = (cause.message ?: "").replace("%", "%25")
                .replace("\r", " ").replace("\n", " | ")
            println("::error::BUILDFAIL[$depth] ${cause.javaClass.name}: $msg")
            cause = cause.cause
            depth++
        }
    }
}
