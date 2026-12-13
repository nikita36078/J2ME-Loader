import com.android.build.api.variant.ResValue
import java.io.File
import java.util.Properties
import java.util.jar.Attributes
import java.util.jar.Manifest

plugins {
    alias(libs.plugins.android.application)
    alias(libs.plugins.room)
}

var midletArchivesBaseName = ""

android {
    compileSdk = libs.versions.compileSdk.get().toInt()
    ndkVersion = libs.versions.ndk.get()
    namespace = "ru.playsoftware.j2meloader"

    defaultConfig {
        applicationId = "ru.playsoftware.j2meloader"
        minSdk = libs.versions.minSdk.get().toInt()
        targetSdk = libs.versions.targetSdk.get().toInt()
        versionCode = 103
        versionName = "1.9.1"
        resValue("string", "app_name", rootProject.name)
        vectorDrawables.useSupportLibrary = true
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
    }

    @Suppress("UnstableApiUsage")
    androidResources {
        generateLocaleConfig = true
    }

    signingConfigs {
        create("release") {
            val keystorePropsFile = rootProject.file("keystore.properties")
            if (keystorePropsFile.exists()) {
                val keystoreProps = Properties().apply {
                    keystorePropsFile.inputStream().use { load(it) }
                }
                keyAlias = keystoreProps.getProperty("keyAlias")
                keyPassword = keystoreProps.getProperty("keyPassword")
                storeFile = keystoreProps.getProperty("storeFile")?.let { file(it) }
                storePassword = keystoreProps.getProperty("storePassword")
            }
        }
    }

    buildTypes {
        release {
            isMinifyEnabled = true
            isShrinkResources = true
            signingConfig = signingConfigs.getByName("release")
        }
        debug {
            applicationIdSuffix = ".debug"
            isJniDebuggable = true
            multiDexEnabled = true
            multiDexKeepProguard = file("multidex-config.pro")
        }
    }

    lint {
        disable += listOf("MissingTranslation", "ExtraTranslation")
    }

    flavorDimensions += "default"
    productFlavors {
        create("play") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
            versionNameSuffix = "-play"
        }
        create("open") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
            versionNameSuffix = "-open"
        }
        create("fdroid") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
        }
        create("dev") {
            buildConfigField("boolean", "FULL_EMULATOR", "true")
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-rules.pro",
                "proguard-common.pro",
            )
            versionNameSuffix = "-dev-" + generateVersionCode()
        }
        // variant dimension for create android port from J2ME app source
        create("midlet") {
            buildConfigField("boolean", "FULL_EMULATOR", "false")
            // configure midlet's port project params here, as default it read from app manifest,
            // placed to 'app/src/midlet/resources/MIDLET-META-INF/MANIFEST.MF'
            val props = getMidletManifestProperties(
                file("src/midlet/resources/MIDLET-META-INF/MANIFEST.MF"),
            )
            val midletName = props.getValue("MIDlet-Name").trim()
            val apkName = midletName.replace(Regex("""[/\\:*?"<>|]"""), "").replace(" ", "_")
            applicationId = "com.example.androidlet.${apkName.lowercase()}"
            versionName = props.getValue("MIDlet-Version")
            resValue("string", "app_name", midletName)
            midletArchivesBaseName = apkName
            proguardFiles(
                getDefaultProguardFile("proguard-android-optimize.txt"),
                "proguard-midlet.pro",
                "proguard-common.pro",
            )
        }
    }

    @Suppress("UnstableApiUsage")
    bundle {
        language {
            enableSplit = false
        }
        density {
            enableSplit = false
        }
        abi {
            enableSplit = true
        }
    }

    externalNativeBuild {
        ndkBuild {
            path = file("src/main/cpp/Android.mk")
        }
    }

    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_21
        targetCompatibility = JavaVersion.VERSION_21
    }

    buildFeatures {
        viewBinding = true
        prefab = true
        buildConfig = true
        resValues = true
    }
}

androidComponents {
    onVariants(selector().all()) { variant ->
        if (variant.buildType == "debug" && variant.flavorName != "midlet") {
            variant.resValues.put(
                variant.makeResValueKey("string", "app_name"),
                ResValue("JL-Debug", null),
            )
        }
        val baseName = if (variant.flavorName == "midlet") {
            "$midletArchivesBaseName-"
        } else {
            "${rootProject.name}-"
        }
        variant.outputs.forEach { output ->
            val versionNameProvider = output.versionName
            output.outputFileName.set(
                versionNameProvider.map { versionName ->
                    "${baseName}${versionName}-${variant.buildType}.apk"
                        .replace(Regex("-+"), "-")
                        .replace(Regex(" +"), "_")
                },
            )
        }
    }
}

fun generateVersionCode(): Int {
    val process = ProcessBuilder("git", "rev-list", "HEAD", "--count")
        .redirectErrorStream(true)
        .start()
    val output = process.inputStream.bufferedReader().use { it.readText() }.trim()
    process.waitFor()
    return output.toInt()
}

fun getMidletManifestProperties(manifestFile: File): Attributes {
    val manifest = Manifest()
    if (manifestFile.exists()) {
        manifestFile.inputStream().use { manifest.read(it) }
    }
    return manifest.mainAttributes
}

room {
    schemaDirectory("$projectDir/schemas")
}

dependencies {
    implementation(project(":dexlib"))

    // Android Jetpack
    implementation(libs.androidx.room.runtime)
    implementation(libs.androidx.room.rxjava2)
    annotationProcessor(libs.androidx.room.compiler)
    implementation(libs.androidx.constraintlayout)
    implementation(libs.androidx.activity)
    implementation(libs.androidx.appcompat)
    implementation(libs.androidx.recyclerview)
    implementation(libs.material)
    implementation(libs.androidx.preference)

    // Networking && APIs
    implementation(libs.volley)
    implementation(libs.gson)
    implementation(libs.guava)

    // Threads, Streams and Archives
    implementation(libs.rxandroid)
    implementation(libs.zip4j)

    // Audio/Video/Graphics
    implementation(libs.pngj)
    implementation(libs.ffmpeg.kit)
    implementation(libs.oboe)
    implementation(libs.bundles.camerax)

    // Android UI
    implementation(libs.filepicker)
    implementation(libs.ambilwarna)

    // Testing && CrashReports
    androidTestImplementation(libs.bundles.android.testing)
    testImplementation(libs.junit)
    implementation(libs.acra.dialog)

    annotationProcessor(libs.kotlin.metadata.jvm)
    compileOnly(libs.auto.service.annotations)
    annotationProcessor(libs.auto.service)
}
