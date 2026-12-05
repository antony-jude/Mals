plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
 namespace = "com.mals.assistant"
 compileSdk = 35
 defaultConfig { applicationId = "com.mals.assistant"; minSdk = 26; targetSdk = 35; versionCode = 21; versionName = "2.0.1" }
 compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
 kotlinOptions { jvmTarget = "17" }
}
