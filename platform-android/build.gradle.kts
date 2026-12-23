plugins { id("com.android.application") version "9.1.1" }
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}
val usePlayAssets = providers.gradleProperty("jmePlayAssets").map { it.toBooleanStrict() }.getOrElse(false)
android {
    namespace = "com.mtsharpgrain.android"
    compileSdk = 36
    defaultConfig {
        applicationId = "com.mtsharpgrain"
        minSdk = 35
        targetSdk = 36
        versionCode = 1
        versionName = "1.0.0"
        ndk { abiFilters += listOf("arm64-v8a", "x86_64") }
    }
    compileOptions {
        sourceCompatibility = JavaVersion.toVersion(21)
        targetCompatibility = JavaVersion.toVersion(21)
        isCoreLibraryDesugaringEnabled = true
    }
    if (usePlayAssets) {
        assetPacks += listOf(":game-assets")
    } else {
        sourceSets["main"].assets.srcDir(rootProject.file("game-assets/src/main/assets"))
    }
    packaging {
        // Some cross-platform dependencies ship iOS frameworks in their Java archives.
        resources.excludes += setOf("META-INF/DEPENDENCIES", "lib/ios/**")
    }
}
dependencies {
    implementation(platform("org.jetbrains.kotlin:kotlin-bom:1.8.22"))
    implementation(project(":app"))
    implementation("org.jmonkeyengine:jme3-android:3.10.0-stable")

    implementation("androidx.fragment:fragment:1.8.9")
    coreLibraryDesugaring("com.android.tools:desugar_jdk_libs:2.1.5")
}


// The project-specific icon.png is supplied separately. Until it is added, use the
// Android default launcher icon so debug builds remain reproducible.
val gameIcon = rootProject.file("icon.png")
if (gameIcon.isFile) {
    apply(from = rootProject.file("gradle/libs/android-icon-gen.gradle"))
    val generateAndroidLauncherIcons = tasks.register("generateAndroidLauncherIcons") {
        inputs.file(gameIcon)
        outputs.dir(layout.projectDirectory.dir("src/main/res"))
        doLast {
            val generator = gradle.extra["generateAndroidIcons"] as groovy.lang.Closure<*>
            generator.call(gameIcon.path, layout.projectDirectory.dir("src/main/res").asFile.path)
        }
    }
    tasks.named("preBuild").configure { dependsOn(generateAndroidLauncherIcons) }
}
