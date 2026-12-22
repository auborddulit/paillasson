import java.security.KeyStore

plugins {
    id("com.android.application")
    id("org.jetbrains.kotlin.android")
}

// Numéro de build fourni par GitHub Actions (1 en local)
val buildNumber = (System.getenv("GITHUB_RUN_NUMBER") ?: "1").toInt()
// Préfixe de version, dans gradle.properties (lu aussi par le workflow de release)
val versionPrefix = providers.gradleProperty("paillasson.version").get()

android {
    namespace = "fr.auborddulit.paillasson"
    compileSdk = 35

    defaultConfig {
        applicationId = "fr.auborddulit.paillasson"
        minSdk = 31
        targetSdk = 35
        versionCode = buildNumber
        versionName = "$versionPrefix.$buildNumber"
    }

    // Clé de signature fournie par GitHub Actions (secrets KEYSTORE_BASE64 / KEYSTORE_PASSWORD,
    // KEY_ALIAS facultatif). Sans elle (build local, fork), l'APK est signé avec la clé de debug
    // et ne peut pas remplacer l'app installée.
    val keystoreFile = System.getenv("KEYSTORE_FILE")?.let { file(it) }?.takeIf { it.exists() }
    val keystorePassword = System.getenv("KEYSTORE_PASSWORD").orEmpty()
    signingConfigs {
        if (keystoreFile != null) {
            create("perso") {
                storeFile = keystoreFile
                storePassword = keystorePassword
                // Sans KEY_ALIAS, on prend la première clé du fichier : on peut donc réutiliser
                // le même .jks que les autres apps.
                keyAlias = System.getenv("KEY_ALIAS")?.takeIf { it.isNotBlank() }
                    ?: KeyStore.getInstance(keystoreFile, keystorePassword.toCharArray())
                        .aliases().nextElement()
                keyPassword = System.getenv("KEY_PASSWORD")?.takeIf { it.isNotBlank() } ?: keystorePassword
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = false
            signingConfig = signingConfigs.findByName("perso") ?: signingConfigs.getByName("debug")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    kotlinOptions {
        jvmTarget = "17"
    }
    testOptions {
        unitTests.isReturnDefaultValues = true
    }
}

dependencies {
    implementation(project(":kit-base"))
    implementation("androidx.recyclerview:recyclerview:1.4.0")

    testImplementation("junit:junit:4.13.2")
    // Vraie implémentation d'org.json pour les tests JVM (celle d'Android n'est qu'un bouchon)
    testImplementation("org.json:json:20240303")
}
