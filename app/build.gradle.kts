plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("com.google.devtools.ksp")
}

android {
    namespace = "ma.juris"
    compileSdk = 35

    defaultConfig {
        applicationId = "ma.juris.marja"
        minSdk = 26
        targetSdk = 35
        versionCode = 1
        versionName = "1.0.0"
    }

    // مفتاح توقيع ثابت: لو وُقّع كل بناء بمفتاح debug يولّده GitHub Actions من جديد لما أمكن تحديث التطبيق فوق
    // النسخة المثبّتة دون حذفها (فتضيع بياناتها). للنشر الرسمي مرّر مفتاحك عبر متغيرات البيئة KEYSTORE_PATH وKEYSTORE_PASSWORD وKEY_ALIAS وKEY_PASSWORD.
    signingConfigs {
        create("marja") {
            storeFile = System.getenv("KEYSTORE_PATH")?.let { file(it) } ?: file("marja-signing.jks")
            storePassword = System.getenv("KEYSTORE_PASSWORD") ?: "marja-open-key"
            keyAlias = System.getenv("KEY_ALIAS") ?: "marja"
            keyPassword = System.getenv("KEY_PASSWORD") ?: "marja-open-key"
        }
    }

    buildTypes {
        debug {
            signingConfig = signingConfigs.getByName("marja")
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro")
            // نسخة release المحسّنة (R8 + ملف Baseline) قابلة للتثبيت مباشرة وموقّعة بالمفتاح الثابت نفسه.
            signingConfig = signingConfigs.getByName("marja")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions { jvmTarget = "17" }
    buildFeatures { compose = true }
    packaging { resources.excludes += "/META-INF/{AL2.0,LGPL2.1}" }
}

dependencies {
    implementation(platform("androidx.compose:compose-bom:2024.09.00"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.foundation:foundation")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.compose.material:material-icons-extended")
    implementation("androidx.activity:activity-compose:1.9.2")
    implementation("androidx.navigation:navigation-compose:2.8.2")
    implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.6")
    implementation("androidx.lifecycle:lifecycle-runtime-compose:2.8.6")
    implementation("androidx.core:core-ktx:1.13.1")
    implementation("androidx.biometric:biometric:1.1.0")
    // يثبّت ملف Baseline Profile (baseline-prof.txt) فيُترجَم كود الإقلاع مسبقاً ويُفتح التطبيق أسرع.
    implementation("androidx.profileinstaller:profileinstaller:1.3.1")

    implementation("androidx.room:room-runtime:2.6.1")
    implementation("androidx.room:room-ktx:2.6.1")
    ksp("androidx.room:room-compiler:2.6.1")

    implementation("androidx.datastore:datastore-preferences:1.1.1")
    implementation("org.jetbrains.kotlinx:kotlinx-coroutines-android:1.8.1")

    testImplementation("junit:junit:4.13.2")
}
