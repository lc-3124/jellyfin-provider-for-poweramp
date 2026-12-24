import java.util.Properties

plugins {
	alias(libs.plugins.android.application)
	alias(libs.plugins.kotlin.compose)
	alias(libs.plugins.kotlin.serialization)
	id("com.google.devtools.ksp")
}

val lcReleaseSigningFile = file(
	System.getenv("RELEASE_SIGNING_PROPERTIES")
		?: "${System.getProperty("user.home")}/.config/jellyfin-provider/release-signing.properties"
)
val lcReleaseSigningProps = Properties().apply {
	if (lcReleaseSigningFile.exists()) {
		lcReleaseSigningFile.inputStream().use { load(it) }
	}
}

android {
	namespace = "me.ishan.jellyfin_saf"
	compileSdk {
		version = release(36) {
			minorApiLevel = 1
		}
	}
	buildFeatures {
		resValues = true
	}
	
	defaultConfig {
		applicationId = "me.ishan.jellyfin_saf"
		minSdk = 26
		targetSdk = 36
		versionName = "1.1.0"
		versionCode = 68
		
		testInstrumentationRunner = "androidx.test.runner.AndroidJUnitRunner"
		
		// 只保留 64 位 ARM 与 x86_64（模拟器 / Chromebook），去掉 32 位
		ndk {
			abiFilters += listOf("armeabi-v7a", "arm64-v8a", "x86", "x86_64")
		}
	}
	
	signingConfigs {
		create("release") {
			val storePath = lcReleaseSigningProps.getProperty("storeFile").orEmpty()
			storeFile = if (storePath.isNotBlank()) file(storePath) else file("missing-release-signing.properties")
			storePassword = lcReleaseSigningProps.getProperty("storePassword").orEmpty()
			keyAlias = lcReleaseSigningProps.getProperty("keyAlias").orEmpty()
			keyPassword = lcReleaseSigningProps.getProperty("keyPassword").orEmpty()
		}
	}
	
	buildTypes {
		release {
			isMinifyEnabled = true
			isShrinkResources = true
			proguardFiles(
				getDefaultProguardFile("proguard-android-optimize.txt"), "proguard-rules.pro"
			)
			signingConfig = signingConfigs.getByName("release")
			resValue("string", "app_version", "${defaultConfig.versionName}")
		}
		debug {
			versionNameSuffix = "-debug"
			resValue("string", "app_version", "${defaultConfig.versionName}-debug")
		}
	}
	compileOptions {
		sourceCompatibility = JavaVersion.VERSION_11
		targetCompatibility = JavaVersion.VERSION_11
	}
	buildFeatures {
		compose = true
		aidl = true
	}
}

dependencies {
	implementation(platform(libs.androidx.compose.bom))
	implementation(libs.androidx.activity.compose)
	implementation(libs.androidx.compose.material3)
	implementation(libs.androidx.compose.material.icons.core)
	implementation(libs.androidx.compose.ui)
	implementation(libs.androidx.compose.ui.graphics)
	implementation(libs.androidx.compose.ui.tooling.preview)
	implementation(libs.androidx.core.ktx)
	implementation(libs.androidx.lifecycle.runtime.ktx)
	implementation(libs.androidx.room.ktx)
	implementation(libs.kotlinx.coroutines.android)
	implementation(libs.kotlinx.serialization.json)
	implementation(libs.okhttp)
	implementation(libs.moshi)
	implementation(libs.jellyfin.core)
	implementation(libs.jellyfin.api)
	implementation(libs.jellyfin.model)
	implementation(libs.shizuku.api)
	implementation(libs.shizuku.provider)
	implementation(libs.slf4j.android)
	implementation(libs.slf4j.api)
	ksp("androidx.room:room-compiler:2.8.4")
	
	testImplementation(libs.junit)
	androidTestImplementation(platform(libs.androidx.compose.bom))
	androidTestImplementation(libs.androidx.compose.ui.test.junit4)
	androidTestImplementation(libs.androidx.espresso.core)
	androidTestImplementation(libs.androidx.junit)
	debugImplementation(libs.androidx.compose.ui.test.manifest)
	debugImplementation(libs.androidx.compose.ui.tooling)
}