import java.util.Properties

plugins {
    id("com.android.library")
    id("org.jetbrains.kotlin.android")
    id("org.jetbrains.kotlin.plugin.compose")
    id("org.jetbrains.kotlin.plugin.serialization")
}

val localProps = Properties().apply {
    val file = rootProject.file("local.properties")
    if (file.exists()) file.inputStream().use { load(it) }
}

fun setting(name: String, default: String = "") =
    (localProps.getProperty(name) ?: System.getenv(name) ?: default).trim()

fun quoted(value: String) = "\"${value.replace("\\", "\\\\").replace("\"", "\\\"")}\""

val addonAuthServer = setting("ADDON_AUTH_SERVER").trimEnd('/')
if (addonAuthServer.isEmpty()) {
    logger.warn("ADDON_AUTH_SERVER is not set (local.properties): addons that ask for Daze auth won't work in this build.")
}
val betaSuffix = rootProject.extra["dazeBetaSuffix"] as String
val versionName = (rootProject.extra["dazeVersionName"] as String) + if (betaSuffix.isEmpty()) "" else "-$betaSuffix"

android {
    namespace = "app.daze.night"
    ndkVersion = "28.2.13676358"
    compileSdk = 37

    defaultConfig {
        minSdk = 26
        testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
        consumerProguardFiles("proguard-rules.pro")

        buildConfigField("String", "VERSION_NAME", quoted(versionName))
        buildConfigField("String", "LASTFM_API_KEY", quoted(setting("LASTFM_API_KEY")))
        buildConfigField("String", "LASTFM_SECRET", quoted(setting("LASTFM_SECRET")))
        buildConfigField("String", "LISTEN_TOGETHER_SERVER", quoted(setting("LISTEN_TOGETHER_SERVER", "https://listen.coax.site").trimEnd('/')))
        buildConfigField("String", "ADDON_AUTH_URL", quoted(addonAuthServer))
    }

    externalNativeBuild {
        cmake {
            path = file("src/main/cpp/CMakeLists.txt")
            version = "3.22.1"
        }
    }

    buildTypes {
        create("benchmark") {
            initWith(getByName("release"))
        }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.VERSION_17
        targetCompatibility = JavaVersion.VERSION_17
    }
    buildFeatures {
        compose = true
        buildConfig = true
    }
    testOptions {
        unitTests {
            isReturnDefaultValues = true
        }
    }
}

kotlin {
    compilerOptions {
        jvmTarget.set(org.jetbrains.kotlin.gradle.dsl.JvmTarget.JVM_17)
    }
}

val newPipeExtractorRaw: Configuration by configurations.creating {
    isTransitive = false
    isCanBeConsumed = false
}
val newPipeExtractorStripped = tasks.register<Jar>("stripNewPipeExtractorUtils") {
    archiveFileName.set("NewPipeExtractor-v0.26.3-noutils.jar")
    destinationDirectory.set(layout.buildDirectory.dir("stripped-libs"))
    from(provider { newPipeExtractorRaw.map { zipTree(it) } }) {
        exclude("org/schabi/newpipe/extractor/utils/Utils.class")
        exclude("org/schabi/newpipe/extractor/utils/Utils\$*.class")
    }
}

dependencies {
    newPipeExtractorRaw("com.github.TeamNewPipe:NewPipeExtractor:v0.26.3")

    api(project(":shared"))
    api(project(":sharedUi"))

    api(platform("androidx.compose:compose-bom:2024.12.01"))
    api("androidx.compose.foundation:foundation:1.10.0")
    api("androidx.compose.ui:ui")
    api("androidx.compose.ui:ui-graphics")
    api("androidx.compose.ui:ui-tooling-preview")
    api("androidx.compose.material3:material3")
    api("androidx.compose.material:material-icons-extended")
    api("androidx.activity:activity-compose:1.9.3")
    api("androidx.lifecycle:lifecycle-runtime-ktx:2.8.7")
    api("androidx.lifecycle:lifecycle-viewmodel-compose:2.8.7")
    api("androidx.lifecycle:lifecycle-process:2.8.7")
    api("androidx.work:work-runtime-ktx:2.10.1")
    api("androidx.core:core-ktx:1.15.0")
    api("androidx.appcompat:appcompat:1.7.0")
    debugImplementation("androidx.compose.ui:ui-tooling")

    api("androidx.media3:media3-exoplayer:1.11.0")
    api("androidx.media3:media3-session:1.11.0")
    api("androidx.media3:media3-common:1.11.0")
    api("androidx.media3:media3-datasource-okhttp:1.11.0")
    api("androidx.media3:media3-transformer:1.11.0")
    api("androidx.media3:media3-effect:1.11.0")
    api("androidx.media3:media3-exoplayer-hls:1.11.0")
    api("androidx.media3:media3-exoplayer-dash:1.11.0")
    api("org.jetbrains.kotlinx:kotlinx-coroutines-guava:1.9.0")

    api("io.coil-kt.coil3:coil-compose:3.0.4")
    api("io.coil-kt.coil3:coil-network-okhttp:3.0.4")
    api("io.coil-kt.coil3:coil-svg:3.0.4")
    api("androidx.palette:palette-ktx:1.0.0")
    api("dev.chrisbanes.haze:haze:1.3.1")
    api("dev.chrisbanes.haze:haze-materials:1.3.1")
    api("com.google.zxing:core:3.5.3")
    api("com.halilibo.compose-richtext:richtext-ui-material3:0.20.0")
    api("com.halilibo.compose-richtext:richtext-commonmark:0.20.0")

    api("io.ktor:ktor-client-core:3.5.2")
    api("io.ktor:ktor-client-okhttp:3.5.2")
    api("io.ktor:ktor-client-content-negotiation:3.5.2")
    api("io.ktor:ktor-client-websockets:3.5.2")
    api("io.ktor:ktor-serialization-kotlinx-json:3.5.2")
    api("org.jetbrains.kotlinx:kotlinx-serialization-json:1.11.0")

    api("com.github.MetrolistGroup.innertubex:innertubex-android:v0.7.0")
    api(files(newPipeExtractorStripped))
    api("com.github.TeamNewPipe:nanojson:e9d656ddb49a412a5a0a5d5ef20ca7ef09549996")
    api("org.jsoup:jsoup:1.22.2")
    api("com.google.code.findbugs:jsr305:3.0.2")
    api("com.google.protobuf:protobuf-javalite:4.35.0")
    api("org.mozilla:rhino:1.8.1")
    api("org.mozilla:rhino-engine:1.8.1")
    api("androidx.security:security-crypto:1.1.0-alpha06")
    api("io.github.dokar3:quickjs-kt-android:1.0.14")
    api("com.hierynomus:smbj:0.15.0")
    api(files("libs/onnxruntime-android-1.28.0-automix.aar"))
    api("com.google.android.gms:play-services-cast-framework:22.2.0")
    api("androidx.mediarouter:mediarouter:1.8.1")
    api("com.google.android.gms:play-services-auth:21.3.0")

    testImplementation("junit:junit:4.13.2")
    testImplementation("com.squareup.okhttp3:mockwebserver:5.3.2")
    testImplementation("org.jetbrains.kotlinx:kotlinx-coroutines-test:1.10.2")
    androidTestImplementation("androidx.test.ext:junit:1.3.0")
    androidTestImplementation("androidx.test.espresso:espresso-core:3.7.0")
}
