import org.jetbrains.kotlin.gradle.dsl.JvmTarget

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.personal.photocoach"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.personal.photocoach"
        // 기준 기기: 갤럭시 S25 Ultra (안드로이드 15+). 33 이상이면 사진 저장에 저장소 권한이 필요 없다.
        minSdk = 33
        targetSdk = 36
        // GitHub Actions 빌드 번호로 올린다 (덮어 설치가 되려면 매번 커져야 함)
        versionCode = (System.getenv("PC_VERSION_CODE") ?: "1").toInt()
        // 기준 기기(S25 Ultra)만 넣어 AI 실행 라이브러리 크기를 줄인다
        ndk { abiFilters += (System.getenv("PC_ABI") ?: "arm64-v8a") }
        versionName = System.getenv("PC_VERSION_NAME") ?: "0.1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    // 서명 키는 저장소 밖(work/_keys/photo-coach)에 두고, Actions 에서는 시크릿으로 받는다.
    val keystorePath: String? = System.getenv("PC_KEYSTORE")
    signingConfigs {
        if (keystorePath != null) {
            create("release") {
                storeFile = file(keystorePath)
                storeType = "pkcs12"
                storePassword = System.getenv("PC_KEYSTORE_PASSWORD")
                keyAlias = "photocoach"
                keyPassword = System.getenv("PC_KEYSTORE_PASSWORD")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            if (keystorePath != null) signingConfig = signingConfigs.getByName("release")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }

    // 모델은 압축하지 않아야 파일째로 메모리에 올린다
    androidResources { noCompress += "tflite" }

    buildFeatures {
        compose = true
        buildConfig = true
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(JvmTarget.JVM_17)
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    // 시험에서 assets 의 json 을 실제로 읽는다 (안드로이드 스텁은 빈 껍데기). APK 에는 안 들어간다
    testImplementation("org.json:json:20240303")
    // 가상 폰에서만 도는 시험(색이 화면과 같은가, 2억 화소 사진). screens.yml 이 돌리고 APK 에는 안 들어간다
    androidTestImplementation("androidx.test:runner:1.6.2")
    androidTestImplementation("androidx.test.ext:junit:1.2.1")
    val composeBom = platform("androidx.compose:compose-bom:2025.08.00")
    implementation(composeBom)
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.animation:animation")

    implementation("androidx.core:core-ktx:1.16.0")
    implementation("androidx.activity:activity-compose:1.10.1")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.9.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.0")

    // 카메라: CameraX (Apache-2.0). 수동 ISO, 셔터, 색은 Camera2Interop 으로 건드린다.
    val camerax = "1.5.3"
    implementation("androidx.camera:camera-core:$camerax")
    implementation("androidx.camera:camera-camera2:$camerax")
    implementation("androidx.camera:camera-lifecycle:$camerax")
    implementation("androidx.camera:camera-view:$camerax")
    // 삼성이 기본 카메라에 쓰는 처리(야간, 인물, HDR, 얼굴 보정, 자동)를 빌려 쓰는 확장 모드
    implementation("androidx.camera:camera-extensions:$camerax")

    // 2초 영상: 찍기는 CameraX, 이어 붙이기는 Media3 Transformer (Apache-2.0). 폰 안에서만 만든다
    implementation("androidx.camera:camera-video:$camerax")
    val media3 = "1.8.0"
    implementation("androidx.media3:media3-common:$media3")
    implementation("androidx.media3:media3-effect:$media3")
    implementation("androidx.media3:media3-transformer:$media3")

    // 카메라 위 유리 패널(뒤 흐림): Haze (Apache-2.0, chrisbanes/haze).
    // 2.x 는 Kotlin 2.4, Compose 1.13 을 요구해서 지금 빌드 판(Kotlin 2.2)에 맞는 1.6.10 을 쓴다.
    implementation("dev.chrisbanes.haze:haze:1.6.10")

    // 폰 안에서 사물 알아보기: LiteRT (Apache-2.0). 모델은 assets/models/subjects.tflite
    implementation("com.google.ai.edge.litert:litert:1.4.0")
}
