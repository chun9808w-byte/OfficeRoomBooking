import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
}

val localSettings = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}
val studentId = providers.gradleProperty("coursework.studentId")
    .orElse(localSettings.getProperty("coursework.studentId", "")).get()
require(studentId.matches(Regex("[a-zA-Z0-9_-]*"))) { "Invalid coursework.studentId" }

android {
    buildFeatures { buildConfig = true }
    namespace = "com.example.officeroombooking"
    compileSdk {
        version = release(37)
    }

    defaultConfig {
        applicationId = "com.example.officeroombooking"
        minSdk = 24
        targetSdk = 37
        versionCode = 1
        versionName = "1.0"
        buildConfigField("String", "STUDENT_ID", "\"$studentId\"")

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    buildTypes {
        release {
            optimization {
                enable = false
            }
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.activity.ktx)
    implementation(libs.appcompat)
    implementation(libs.constraintlayout)
    implementation(libs.material)
    testImplementation(libs.junit)
    androidTestImplementation(libs.espresso.core)
    androidTestImplementation(libs.ext.junit)
}
