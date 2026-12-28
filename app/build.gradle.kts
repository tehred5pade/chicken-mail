import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.ksp)
}

val gmailOAuthClientId: String = (project.findProperty("CHICKEN_GMAIL_CLIENT_ID") as String?)
    ?.trim()
    .orEmpty()

val oauthRedirectScheme: String = if (gmailOAuthClientId.endsWith(".apps.googleusercontent.com")) {
    "com.googleusercontent.apps.${gmailOAuthClientId.removeSuffix(".apps.googleusercontent.com")}"
} else {
    "com.chicken.mail"
}

val keystorePropsFile = rootProject.file("signing/keystore.properties")
val keystoreProps = Properties().apply {
    if (keystorePropsFile.exists()) {
        keystorePropsFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.chicken.mail"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.chicken.mail"
        minSdk = 26
        targetSdk = 35
        versionCode = 7
        versionName = "0.3.4"

        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        buildConfigField("String", "GMAIL_OAUTH_CLIENT_ID", "\"$gmailOAuthClientId\"")
        buildConfigField("String", "OAUTH_REDIRECT_SCHEME", "\"$oauthRedirectScheme\"")
        manifestPlaceholders["oauthRedirectScheme"] = oauthRedirectScheme
    }

    dependenciesInfo {
        // Required by F-Droid reproducible builds: omit Google Play's encrypted dependency signing block
        includeInApk = false
        includeInBundle = false
    }

    flavorDimensions += "distribution"
    productFlavors {
        create("foss") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SELF_UPDATER", "false")
            buildConfigField("boolean", "HAS_GMS_AUTH", "false")
        }
        create("github") {
            dimension = "distribution"
            buildConfigField("boolean", "ENABLE_SELF_UPDATER", "true")
            buildConfigField("boolean", "HAS_GMS_AUTH", "true")
        }
    }

    signingConfigs {
        create("chicken") {
            val ksPath = keystoreProps.getProperty("storeFile")
            val ks = if (!ksPath.isNullOrBlank()) rootProject.file(ksPath) else null
            if (ks != null && ks.exists()) {
                storeFile = ks
                storePassword = keystoreProps.getProperty("storePassword")
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        debug {
            if (signingConfigs.getByName("chicken").storeFile != null) {
                signingConfig = signingConfigs.getByName("chicken")
            }
        }
        release {
            isMinifyEnabled = false
            if (signingConfigs.getByName("chicken").storeFile != null) {
                signingConfig = signingConfigs.getByName("chicken")
            }
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro"
            )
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
        compose = true
        buildConfig = true
    }

    packaging {
        resources {
            excludes += setOf(
                "/META-INF/{AL2.0,LGPL2.1}",
                "META-INF/NOTICE.md",
                "META-INF/LICENSE.md",
                "META-INF/NOTICE",
                "META-INF/LICENSE"
            )
        }
    }
}

dependencies {
    implementation(libs.androidx.browser)
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.activity.compose)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)
    implementation(libs.androidx.navigation.compose)

    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)

    implementation(libs.androidx.work.runtime.ktx)
    implementation(libs.androidx.datastore.preferences)
    implementation(libs.androidx.security.crypto)

    implementation(libs.okhttp)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.android.mail)
    implementation(libs.android.activation)

    // Proprietary Google Play Services auth is isolated strictly to the `github` flavor
    "githubImplementation"(libs.kotlinx.coroutines.play.services)
    "githubImplementation"(libs.play.services.auth)

    testImplementation(libs.junit)
    debugImplementation(libs.androidx.ui.tooling)
}
