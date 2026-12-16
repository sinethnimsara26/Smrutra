plugins {
    id("com.android.application") version "8.13.2"
    id("org.jetbrains.kotlin.android") version "2.3.21"
    id("org.jetbrains.kotlin.plugin.compose") version "2.3.21"
    id("org.jetbrains.kotlin.kapt") version "2.3.21"
}

val journeyDemo = providers.gradleProperty("journeyDemo").isPresent
val auditSandbox = providers.gradleProperty("auditSandbox").isPresent
check(!journeyDemo || !auditSandbox) { "Demo and audit package modes are mutually exclusive" }

android {
    namespace = "com.smrutra.app"
    compileSdk = 36
    ndkVersion = "27.2.12479018"
    defaultConfig {
        applicationId = "com.smrutra.app"
        minSdk = 26
        targetSdk = 36
        versionCode = 9
        if (auditSandbox) applicationIdSuffix = ".audit"
        if (journeyDemo) applicationIdSuffix = ".demo"
        manifestPlaceholders["launcherLabel"] = if (journeyDemo) "Smrutra Demo" else "@string/app_name"
        versionName = "0.5.1-dev"
        ndk { abiFilters += "arm64-v8a" }
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }
    if (providers.gradleProperty("auditSandbox").isPresent) {
        sourceSets.named("debug") {
            manifest.srcFile("src/audit/AndroidManifest.xml")
            java.srcDir("src/audit/java")
            assets.srcDir(layout.buildDirectory.dir("fontAudit"))
        }
    }
    buildFeatures { compose = true }
    if (journeyDemo) sourceSets.named("main") { assets.srcDir(layout.buildDirectory.dir("journeyDemoAssets")) }
    sourceSets.named("androidTest") { assets.srcDir("schemas") }
    sourceSets.named("main") {
        jniLibs.srcDir(layout.buildDirectory.dir("rustJni"))
        assets.srcDir(layout.buildDirectory.dir("rustAssets"))
        assets.srcDir(layout.buildDirectory.dir("localCastAssets"))
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
}

kotlin { compilerOptions { jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17) } }

dependencies {
    implementation("androidx.activity:activity-compose:1.11.0")
    implementation(platform("androidx.compose:compose-bom:2026.01.01"))
    implementation("androidx.compose.material3:material3")
    implementation("androidx.core:core-ktx:1.17.0")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.9.4")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.9.4")
    implementation("androidx.room:room-runtime:2.7.2")
    implementation("androidx.room:room-ktx:2.7.2")
    kapt("androidx.room:room-compiler:2.7.2")
    // Room's processor also inspects the stdlib, which carries Kotlin 2.3 metadata.
    kapt("org.jetbrains.kotlin:kotlin-metadata-jvm:2.3.21")
    testImplementation("junit:junit:4.13.2")
    androidTestImplementation("androidx.test:runner:1.7.0")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
}

kapt { arguments { arg("room.schemaLocation", file("schemas").absolutePath) } }

val requireNativePackage by tasks.registering {
    val library = layout.buildDirectory.file("rustJni/arm64-v8a/libsmrutra_android.so")
    val sample = layout.buildDirectory.file("rustAssets/demo.smrpack")
    doLast {
        check(library.get().asFile.isFile && sample.get().asFile.isFile) {
            "Build the native scheduler and sample pack with android/build-android.ps1 first."
        }
    }
}

tasks.matching { it.name == "mergeDebugJniLibFolders" || it.name == "mergeReleaseJniLibFolders" }
    .configureEach { dependsOn(requireNativePackage) }
