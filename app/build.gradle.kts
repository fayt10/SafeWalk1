plugins {
    alias(libs.plugins.android.application)
    id("com.google.gms.google-services")
}
configurations.all {
    resolutionStrategy.eachDependency {
        if (requested.group == "com.google.android.gms" &&
            requested.name == "play-services-base") {
            useVersion("18.3.0")
            because("18.5.0 uses color format unsupported by current AGP")
        }
    }
}
android {
    namespace = "com.example.safewalk_"
    compileSdk = 36

    defaultConfig {
        applicationId = "com.example.safewalk_"
        minSdk = 26
        targetSdk = 36
        versionCode = 1
        versionName = "1.0"
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"

        // ✅ Kotlin DSL syntax — use mapOf() not [:]
        manifestPlaceholders["MAPS_API_KEY"] = project.findProperty("MAPS_API_KEY") ?: ""
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_11
        targetCompatibility = JavaVersion.VERSION_11
    }
}

dependencies {
    implementation(libs.appcompat)
    implementation(libs.material)
    implementation(libs.activity)
    implementation(libs.constraintlayout)

    // Play Services
    implementation("com.google.android.gms:play-services-base:18.3.0")
    implementation("com.google.android.gms:play-services-location:21.3.0")

        implementation("com.google.android.gms:play-services-maps:19.0.0")
        implementation("com.google.android.gms:play-services-location:21.3.0")

    // OSMDroid
    implementation("org.osmdroid:osmdroid-android:6.1.18")

    // Firebase BOM
    implementation(platform("com.google.firebase:firebase-bom:34.0.0"))

    // Firebase dependencies — each excludes play-services-base
    implementation("com.google.firebase:firebase-auth") {
        exclude(group = "com.google.android.gms", module = "play-services-base")
    }
    implementation("com.google.firebase:firebase-firestore") {
        exclude(group = "com.google.android.gms", module = "play-services-base")
    }
    implementation("com.google.firebase:firebase-messaging") {
        exclude(group = "com.google.android.gms", module = "play-services-base")
    }
    implementation("com.google.firebase:firebase-analytics") {
        exclude(group = "com.google.android.gms", module = "play-services-base")
    }

    // Testing
    testImplementation(libs.junit)
    androidTestImplementation(libs.ext.junit)
    androidTestImplementation(libs.espresso.core)
}