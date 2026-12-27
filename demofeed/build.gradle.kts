plugins { id("com.android.application"); id("org.jetbrains.kotlin.android") }
android {
    namespace = "com.suare.demofeed"; compileSdk = 36
    defaultConfig { minSdk = 26; targetSdk = 35; versionCode = 1; versionName = "1" }
    flavorDimensions += "app"
    productFlavors {
        create("sinema") { applicationId = "com.suare.demofeed.video"; manifestPlaceholders["label"] = "Sinema" }
        create("kanal") { applicationId = "com.suare.demofeed.kanal"; manifestPlaceholders["label"] = "Kanal" }
        create("oynatici") { applicationId = "com.suare.demofeed.player"; manifestPlaceholders["label"] = "Oynatıcı" }
    }
    compileOptions { sourceCompatibility = JavaVersion.VERSION_17; targetCompatibility = JavaVersion.VERSION_17 }
}
kotlin { jvmToolchain(17) }
