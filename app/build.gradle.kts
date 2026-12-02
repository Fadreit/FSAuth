import java.util.Properties

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.kotlin.android)
    alias(libs.plugins.kotlin.compose)
    alias(libs.plugins.kotlin.serialization)
    alias(libs.plugins.ksp)
    alias(libs.plugins.hilt.android)
}

val keystorePropertiesFile = rootProject.file("keystore.properties")
val keystoreProperties = Properties().apply {
    if (keystorePropertiesFile.exists()) {
        keystorePropertiesFile.inputStream().use { load(it) }
    }
}

android {
    namespace = "com.fsauth.app"
    compileSdk = 35

    defaultConfig {
        applicationId = "com.fsauth.app"
        minSdk = 28
        targetSdk = 35
        versionCode = 120
        versionName = "1.2.0"

        vectorDrawables {
            useSupportLibrary = true
        }
    }

    signingConfigs {
        if (keystorePropertiesFile.exists()) {
            create("release") {
                val storeFilePath = keystoreProperties.getProperty("storeFile")
                if (!storeFilePath.isNullOrBlank()) {
                    storeFile = rootProject.file(storeFilePath)
                }
                storePassword = keystoreProperties.getProperty("storePassword")
                keyAlias = keystoreProperties.getProperty("keyAlias")
                keyPassword = keystoreProperties.getProperty("keyPassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            if (keystorePropertiesFile.exists()) {
                signingConfig = signingConfigs.getByName("release")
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

    sourceSets {
        getByName("main") {
            assets.srcDir(layout.buildDirectory.dir("generated/assets/embeddedDocs"))
        }
    }

    testOptions {
        unitTests.isReturnDefaultValues = true
    }

    packaging {
        resources {
            excludes += "/META-INF/{AL2.0,LGPL2.1}"
        }
    }
}

ksp {
    arg("room.schemaLocation", "$projectDir/schemas")
    arg("room.incremental", "true")
    arg("room.generateKotlin", "true")
}

dependencies {
    implementation(libs.androidx.core.ktx)
    implementation(libs.androidx.lifecycle.runtime.ktx)
    implementation(libs.androidx.lifecycle.runtime.compose)
    implementation(libs.androidx.lifecycle.viewmodel.compose)
    implementation(libs.androidx.lifecycle.process)
    implementation(libs.androidx.activity.compose)
    implementation(libs.kotlinx.coroutines.android)
    implementation(libs.kotlinx.serialization.json)

    implementation(platform(libs.androidx.compose.bom))
    implementation(libs.androidx.ui)
    implementation(libs.androidx.ui.graphics)
    implementation(libs.androidx.ui.tooling.preview)
    implementation(libs.androidx.material3)
    implementation(libs.androidx.material.icons.extended)

    // Hilt DI
    implementation(libs.hilt.android)
    ksp(libs.hilt.compiler)

    // Room + SQLCipher + DataStore
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.ktx)
    ksp(libs.androidx.room.compiler)
    implementation(libs.sqlcipher.android)
    implementation(libs.androidx.sqlite.ktx)
    implementation(libs.androidx.datastore.preferences)

    // Crypto & Biometrics
    implementation(libs.argon2kt)
    implementation(libs.androidx.biometric)

    // Offline QR Scanning (CameraX + ZXing)
    implementation(libs.androidx.camera.core)
    implementation(libs.androidx.camera.camera2)
    implementation(libs.androidx.camera.lifecycle)
    implementation(libs.androidx.camera.view)
    implementation(libs.zxing.core)

    // Offline Pinyin, Autofill Inline Suggestions & Android 14+ Passkey Provider
    implementation(libs.pinyin4j)
    implementation(libs.androidx.autofill)
    implementation(libs.androidx.credentials)

    debugImplementation(libs.androidx.ui.tooling)

    // JVM Unit Tests (Golden Suites 1, 2, 3)
    testImplementation(libs.junit)
    testImplementation(libs.kotlinx.coroutines.test)
    testImplementation(libs.bouncycastle.bcprov)
}

/**
 * Hard security gate per fsauth.md 5.5 & backend-handoff.md 8.1:
 * Verifies that merged AndroidManifest.xml files NEVER contain android.permission.INTERNET.
 */
tasks.register("verifyNoInternetPermission") {
    group = "verification"
    description = "Fails the build if any merged AndroidManifest.xml requests android.permission.INTERNET."
    doLast {
        val candidateDirs = listOf(
            layout.buildDirectory.dir("intermediates/merged_manifest").get().asFile,
            layout.buildDirectory.dir("intermediates/merged_manifests").get().asFile
        ).filter { it.exists() }
        val manifests = candidateDirs
            .flatMap { dir -> dir.walkTopDown().filter { it.isFile && it.name == "AndroidManifest.xml" }.toList() }
            .distinctBy { it.canonicalPath }
        require(manifests.isNotEmpty()) {
            "Expected at least one merged AndroidManifest.xml to verify under build/intermediates/merged_manifest(s)."
        }
        val internetPermRegex = Regex("""<uses-permission\b[^>]*android\.permission\.INTERNET[^>]*>""")
        val xmlCommentRegex = Regex("""<!--.*?-->""", setOf(RegexOption.DOT_MATCHES_ALL))
        for (manifest in manifests) {
            val stripped = xmlCommentRegex.replace(manifest.readText(), "")
            if (internetPermRegex.containsMatchIn(stripped)) {
                throw GradleException(
                    "SECURITY GATE VIOLATION: android.permission.INTERNET detected in merged manifest: ${manifest.absolutePath}"
                )
            }
        }
        logger.lifecycle("FSAuth Security Gate PASSED: Verified ${manifests.size} merged manifest(s) contain ZERO INTERNET permission.")
    }
}

val syncEmbeddedDocs = tasks.register<Sync>("syncEmbeddedDocs") {
    group = "build"
    description = "Embeds root README.md, LICENSE, docs/CHANGELOG.md, and docs/USER_AGREEMENT.md into APK assets."
    into(layout.buildDirectory.dir("generated/assets/embeddedDocs"))
    into("docs") {
        from(rootProject.file("README.md"))
        from(rootProject.file("docs/CHANGELOG.md"))
        from(rootProject.file("docs/USER_AGREEMENT.md"))
        from(rootProject.file("LICENSE")) {
            rename { "LICENSE.txt" }
        }
    }
}

afterEvaluate {
    tasks.named("preBuild") {
        dependsOn(syncEmbeddedDocs)
    }
    tasks.matching {
        it.name.endsWith("Assets") || it.name.contains("Lint", ignoreCase = true)
    }.configureEach {
        dependsOn(syncEmbeddedDocs)
    }
    tasks.matching { it.name.startsWith("process") && it.name.endsWith("MainManifest") }.configureEach {
        finalizedBy("verifyNoInternetPermission")
    }
}
