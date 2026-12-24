import java.text.SimpleDateFormat
import java.util.Date
import java.util.Properties
import java.util.TimeZone
import java.util.zip.CRC32
import java.util.zip.ZipFile
import javax.inject.Inject
import com.android.build.api.artifact.SingleArtifact
import org.gradle.api.artifacts.component.ModuleComponentIdentifier

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
}

android {
    namespace = "com.goodbrainrot.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.goodbrainrot.app"
        minSdk = 29
        targetSdk = 35
        versionCode = 237
        versionName = "6.6"

        // Date de build injectee dans l'app (visible dans les Options).
        val buildTime = SimpleDateFormat("dd/MM/yyyy HH:mm").apply {
            timeZone = TimeZone.getTimeZone("Europe/Paris")
        }.format(Date())
        buildConfigField("String", "BUILD_TIME", "\"$buildTime\"")
    }

    // Signature release : keystore locale HORS dépôt, dans le dossier frère ../GoodBrainRot-keys/.
    // Si le fichier keystore.properties est absent, le build release reste possible mais non signé.
    val ksProps = Properties().apply {
        val f = rootProject.file("../GoodBrainRot-keys/keystore.properties")
        if (f.exists()) f.inputStream().use { load(it) }
    }
    if (ksProps.getProperty("storeFile") != null) {
        signingConfigs {
            create("release") {
                storeFile = file(ksProps.getProperty("storeFile"))
                storePassword = ksProps.getProperty("storePassword")
                keyAlias = ksProps.getProperty("keyAlias")
                keyPassword = ksProps.getProperty("keyPassword")
            }
        }
    }

    // Clé « publique » (APK partagés) : lue par le build racine, voir publicKeyProps.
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
        release {
            // R8 sur le code uniquement. PAS de shrinkResources : beaucoup de drawables sont
            // chargés par nom via getIdentifier() et seraient supprimés à tort.
            isMinifyEnabled = true
            isShrinkResources = false
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
            signingConfigs.findByName("release")?.let { signingConfig = it }
        }
        // Variante légère pour l'auteur (source « PC » de l'appli Updater) : code minifié, mais clé de DEBUG,
        // donc elle s'installe par-dessus l'appli debug en gardant profils et scores.
        create("light") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.getByName("debug")
            matchingFallbacks += "release"
        }
        // Variante publiée sur GitHub : clé publique, sans les sons non redistribuables (voir plus bas).
        // Sans le fichier de clé (autre machine), l'APK est simplement non signé.
        create("public") {
            initWith(getByName("release"))
            signingConfig = signingConfigs.findByName("public")
            matchingFallbacks += "release"
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    // (tests sur le PC : android.util.Log et compagnie ne font rien au lieu de lever une exception)
    testOptions { unitTests.isReturnDefaultValues = true }
    // Bibliothèque native du miroir : comprimée dans l'APK (4 fois moins à télécharger).
    packaging {
        jniLibs.useLegacyPackaging = true
        // (x86 32 bits : aucun téléphone ; le jeu y marcherait sans caméra)
        jniLibs.excludes += "lib/x86/libtensorflowlite_jni.so"
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
}

/** Cris LaSonotheque : libres d'usage mais PAS de redistribution (voir .gitignore et CREDITS.md). */
val nonRedistributableSounds = listOf("cow", "goat", "hen", "horse", "sheep", "rooster").map { "sounds/$it.ogg" }

/** Copie des assets fusionnés sans les fichiers de [excluded] (chemins relatifs au dossier assets). */
abstract class FilterAssets : DefaultTask() {
    @get:InputDirectory @get:PathSensitive(PathSensitivity.RELATIVE) abstract val input: DirectoryProperty
    @get:Input abstract val excluded: ListProperty<String>
    @get:OutputDirectory abstract val output: DirectoryProperty
    @get:Inject abstract val fs: FileSystemOperations

    @TaskAction fun run() {
        fs.sync {
            from(input) { exclude(excluded.get()) }
            into(output)
        }
    }
}

/** Fait échouer le build si un son interdit est dans l'APK, sous son nom ou (même contenu) sous un autre. */
abstract class VerifyNoForbiddenSounds : DefaultTask() {
    @get:InputDirectory abstract val apkDir: DirectoryProperty
    @get:Input abstract val excluded: ListProperty<String>
    @get:InputFiles abstract val localCopies: ConfigurableFileCollection

    @TaskAction fun run() {
        val crcs = localCopies.files.filter { it.exists() }.associate { f ->
            CRC32().apply { update(f.readBytes()) }.value to f.name
        }
        val apks = apkDir.get().asFile.walk().filter { it.extension == "apk" }.toList()
        check(apks.isNotEmpty()) { "No APK found in ${apkDir.get().asFile}" }
        for (apk in apks) ZipFile(apk).use { zip ->
            for (e in zip.entries()) {
                val bad = excluded.get().firstOrNull { e.name == "assets/$it" } ?: crcs[e.crc]
                if (bad != null) throw GradleException("${apk.name} contains a non-redistributable sound: ${e.name} ($bad)")
            }
        }
    }
}

androidComponents {
    // Écran « Crédits » : ses données sont refaites à chaque build depuis CREDITS-ASSETS.md et CREDITS.md
    // (buildSrc/src/main/java/CreditsTask.java) ; une ligne illisible ou un fichier sans crédit arrête le build.
    onVariants { variant ->
        val credits = tasks.register<CreditsTask>("generate${variant.name.replaceFirstChar { it.uppercase() }}Credits") {
            docs.from(rootProject.file("CREDITS-ASSETS.md"), rootProject.file("CREDITS.md"))
            licenseTexts.from(rootProject.fileTree("licenses"), rootProject.file("LICENSE"))
            mainDir.set(file("src/main"))
            libraryGroups.set(variant.runtimeConfiguration.incoming.artifacts.resolvedArtifacts.map { set ->
                set.mapNotNull { (it.id.componentIdentifier as? ModuleComponentIdentifier)?.group }.toSet()
            })
        }
        variant.sources.assets?.addGeneratedSourceDirectory(credits, CreditsTask::getOutputDir)
    }
    // Dex compressé dans les variantes à télécharger : une mise à jour change tout le dex, autant qu'il soit petit.
    // (Android l'extrait à l'installation : pas d'effet sur le démarrage.)
    listOf("light", "public").forEach { type ->
        onVariants(selector().withBuildType(type)) { it.packaging.dex.useLegacyPackaging.set(true) }
    }
    onVariants(selector().withBuildType("public")) { variant ->
        val filter = tasks.register<FilterAssets>("filterPublicAssets") { excluded.set(nonRedistributableSounds) }
        variant.artifacts.use(filter)
            .wiredWithDirectories(FilterAssets::input, FilterAssets::output)
            .toTransform(SingleArtifact.ASSETS)
        val verify = tasks.register<VerifyNoForbiddenSounds>("verifyPublicApk") {
            apkDir.set(variant.artifacts.get(SingleArtifact.APK))
            excluded.set(nonRedistributableSounds)
            localCopies.from(nonRedistributableSounds.map { file("src/main/assets/$it") })
        }
        tasks.matching { it.name == "assemblePublic" }.configureEach { dependsOn(verify) }
    }
}

dependencies {
    implementation("androidx.core:core-ktx:1.15.0")
    implementation("androidx.appcompat:appcompat:1.7.0")
    implementation("androidx.activity:activity-compose:1.9.3")
    implementation("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    implementation(platform("androidx.compose:compose-bom:2024.12.01"))
    implementation("androidx.compose.ui:ui")
    implementation("androidx.compose.ui:ui-graphics")
    implementation("androidx.compose.material3:material3")
    implementation("androidx.navigation:navigation-compose:2.8.5")
    // Le miroir magique : le moteur de calcul SEUL (Apache 2.0, aucune permission). Ni MediaPipe Tasks ni ML Kit : les deux
    // ajoutent la permission INTERNET et envoient des statistiques d'usage.
    implementation("com.google.ai.edge.litert:litert:1.4.0")
    debugImplementation("androidx.compose.ui:ui-tooling")
    // tests JVM : banc d'équilibrage du jeu de voiture (robots qui jouent sur le vrai modèle)
    testImplementation("junit:junit:4.13.2")
    implementation("androidx.compose.ui:ui-tooling-preview")
}
