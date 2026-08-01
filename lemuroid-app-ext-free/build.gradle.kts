plugins {
    id("com.android.library")
    id("kotlin-android")
    id("kotlin-kapt")
}

// RetroFork: OneDrive sign-in needs the Azure client id and the app's own signature hash, and
// neither belongs in git. CI supplies the client id from the MSAL_CLIENT_ID secret; the hash is
// derived from the release keystore and is not secret (it is recomputed from every shipped APK),
// but it is kept alongside so a fork with a different keystore only has to change one place.
val oneDriveClientId = System.getenv("RETROFORK_ONEDRIVE_CLIENT_ID").orEmpty()
val oneDriveSignatureHash =
    System.getenv("RETROFORK_ONEDRIVE_SIGNATURE_HASH")
        ?.takeIf { it.isNotBlank() }
        ?: "0DWkpBbC50T6CvH970JwqVYlQpI="

android {
    kotlinOptions {
        jvmTarget = "17"
    }
    namespace = "com.swordfish.lemuroid.ext"

    buildFeatures {
        buildConfig = true
    }

    defaultConfig {
        buildConfigField("String", "ONEDRIVE_CLIENT_ID", "\"$oneDriveClientId\"")
        buildConfigField("String", "ONEDRIVE_SIGNATURE_HASH", "\"$oneDriveSignatureHash\"")

        // The redirect URI has to appear in the manifest's intent filter, and manifest
        // placeholders are the only way to get a build-time value in there.
        manifestPlaceholders["oneDriveSignatureHash"] = oneDriveSignatureHash
    }
}

dependencies {
    implementation(project(":retrograde-util"))
    implementation(project(":retrograde-app-shared"))

    implementation(deps.libs.retrofit)
    implementation(deps.libs.kotlinxCoroutinesAndroid)

    // Deliberately NOT MSAL: it pulls play-services-fido and credentials-play-services-auth,
    // which would defeat the point of the free flavour, plus display-mask which is not on Maven
    // Central. The OAuth2 + PKCE flow is implemented directly on OkHttp instead.
    implementation(deps.libs.okHttp3)
    implementation("androidx.browser:browser:1.7.0")

    testImplementation("junit:junit:4.13.2")
    // Pinned to the project's okhttp version so tests exercise the same client the app uses.
    testImplementation("com.squareup.okhttp3:mockwebserver:4.9.1")
    // Android stubs org.json in unit tests; this provides a real implementation.
    testImplementation("org.json:json:20240303")
}
