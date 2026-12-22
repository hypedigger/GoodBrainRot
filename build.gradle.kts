import java.util.Properties

plugins {
    id("com.android.application") version "9.2.1" apply false
    id("org.jetbrains.kotlin.android") version "2.2.10" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.2.10" apply false
}

// Clé de signature des APK partagés (variantes « public » de :app et :updater), HORS dépôt.
// Autre emplacement : -Pgbr.publicKeyProps=<fichier> ou variable GBR_PUBLIC_KEY_PROPS. Fichier absent = APK non signés.
extra["publicKeyProps"] = run {
    val path = providers.gradleProperty("gbr.publicKeyProps")
        .orElse(providers.environmentVariable("GBR_PUBLIC_KEY_PROPS"))
        .getOrElse("../GoodBrainRot-keys/public.properties")
    val f = file(path)
    val p = Properties()
    if (f.exists()) f.inputStream().use { p.load(it) }
    p.entries.associate { it.key.toString() to it.value.toString() }
}
