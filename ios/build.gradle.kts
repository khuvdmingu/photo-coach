import org.jetbrains.kotlin.gradle.plugin.mpp.KotlinNativeTarget

plugins {
    kotlin("multiplatform") version "2.5.0"
    kotlin("plugin.compose") version "2.5.0"
}

val compose = "1.13.0"

/** 안드로이드판 코드와 자료를 build/shared 로 옮긴다 (고칠 자리를 못 찾으면 여기서 멈춘다) */
val share by tasks.registering(Exec::class) {
    val app = file("../app/src/main")
    inputs.dir(app.resolve("java/com/personal/photocoach"))
    inputs.dir(app.resolve("assets"))
    inputs.dir(app.resolve("res/drawable-nodpi"))
    inputs.files("tools/share.py", "coach-ios.json")
    outputs.dir(layout.buildDirectory.dir("shared"))
    commandLine(if (System.getProperty("os.name").startsWith("Windows")) "python" else "python3", "tools/share.py")
}

kotlin {
    listOf<KotlinNativeTarget>(iosArm64(), iosSimulatorArm64()).forEach {
        it.binaries.framework {
            baseName = "Shared"
            isStatic = true
            binaryOption("bundleId", "com.khuvdmingu.photocoach.shared")
        }
    }
    compilerOptions {
        optIn.addAll(
            "kotlinx.cinterop.ExperimentalForeignApi",
            "kotlinx.cinterop.BetaInteropApi",
            "androidx.compose.ui.ExperimentalComposeUiApi",
        )
        // 안드로이드판과 같이 쓰는 코드에는 아이폰판이 안 쓰는 값이 남아 있다
        suppressWarnings = true
    }
    sourceSets {
        iosMain {
            kotlin.srcDir(share.map { layout.buildDirectory.dir("shared/kotlin").get() })
            dependencies {
                implementation("org.jetbrains.compose.runtime:runtime:$compose")
                implementation("org.jetbrains.compose.runtime:runtime-saveable:$compose")
                implementation("org.jetbrains.compose.foundation:foundation:$compose")
                implementation("org.jetbrains.compose.animation:animation:$compose")
                implementation("org.jetbrains.compose.ui:ui:$compose")
                implementation("org.jetbrains.compose.ui:ui-backhandler:$compose")
                implementation("dev.chrisbanes.haze:haze:2.3.0")
                implementation("dev.chrisbanes.haze:haze-blur:2.3.0")
            }
        }
    }
}
