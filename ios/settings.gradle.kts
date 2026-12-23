// 아이폰판만 따로 짓는 Gradle 프로젝트. 안드로이드판(저장소 맨 위)과 도구 판이 달라 섞지 않는다.
//   ./gradlew -p ios linkReleaseFrameworkIosArm64
pluginManagement {
    repositories {
        mavenCentral()
        google()
        gradlePluginPortal()
    }
}

dependencyResolutionManagement {
    repositories {
        mavenCentral()
        google()
    }
}

rootProject.name = "Shared"
