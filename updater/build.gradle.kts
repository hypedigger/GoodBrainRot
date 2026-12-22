plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Petite appli à part qui met GoodBrainRot à jour (GoodBrainRot elle-même n'a pas accès au réseau).
// Aucune dépendance AndroidX : l'APK reste minuscule.
android {
    namespace = "com.goodbrainrot.updater"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.goodbrainrot.updater"
        minSdk = 29
        targetSdk = 35
        versionCode = 3
        versionName = "1.2"

        val github = "https://github.com/hypedigger/GoodBrainRot/releases/latest/download/"
        buildConfigField("String", "GITHUB_BASE", "\"$github\"")
    }

    @Suppress("UNCHECKED_CAST")
    val publicKey = rootProject.extra["publicKeyProps"] as Map<String, String>
    if (publicKey["storeFile"] != null) {
        signingConfigs {
            create("public") {
                storeFile = file(publicKey.getValue("storeFile"))
                storePassword = publicKey["storePassword"]
                keyAlias = publicKey["keyAlias"]
                keyPassword = publicKey["keyPassword"]
            }
        }
    }

    buildTypes {
        debug {
            // Essais : -Pgbr.githubBase=http://… remplace GitHub par un serveur local (jamais dans les autres variantes).
            providers.gradleProperty("gbr.githubBase").orNull?.let { buildConfigField("String", "GITHUB_BASE", "\"$it\"") }
        }
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            proguardFiles(getDefaultProguardFile("proguard-android-optimize.txt"))
        }
        // Mêmes variantes que :app — « light » : clé de debug, pour la source PC ; « public » : clé publique, pour GitHub.
        create("light") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
        }
        create("public") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.findByName("public")
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    buildFeatures {
        buildConfig = true
    }
}

dependencies {
    testImplementation("junit:junit:4.13.2")
    testImplementation("org.json:json:20240303")     // org.json n'est qu'une coquille vide dans les tests JVM
}
