plugins { id("com.android.application") }  // Kotlin is built into AGP 9
android {
    namespace = "app.phantom"
    compileSdk = 36
    defaultConfig {
        applicationId = "app.phantom"
        minSdk = 31
        targetSdk = 36
        versionCode = 1
        versionName = "0.2.0"
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
    packaging { resources.excludes += "META-INF/versions/**" }
}
dependencies { implementation(project(":core")) }
