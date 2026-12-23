plugins { `java-library` }
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}
tasks.withType<JavaCompile>().configureEach {
    options.release.set(21)
    options.encoding = "UTF-8"
}
dependencies {
    api("org.jmonkeyengine:jme3-core:3.10.0-stable")
    implementation("org.jmonkeyengine:jme3-plugins-json:3.10.0-stable")
    implementation("org.jmonkeyengine:jme3-plugins-json-gson:3.10.0-stable")
    runtimeOnly("org.jmonkeyengine:jme3-jogg:3.10.0-stable")
    implementation("org.jmonkeyengine:jme3-effects:3.10.0-stable")
    implementation("org.jmonkeyengine:jme3-plugins:3.10.0-stable")
    implementation("org.jmonkeyengine:jme3-networking:3.10.0-stable")
    implementation("org.jmonkeyengine:jme3-saferallocator:3.10.0-stable")

    // Game specials carried from the 3.9 single-module build
    implementation("com.epagagames:particlemonkey:1.1.0")
    implementation("org.graalvm.polyglot:polyglot:24.1.1")
    implementation("org.graalvm.polyglot:js-community:24.1.1")
    implementation("org.codehaus.janino:janino:3.1.12")
    implementation("org.java-websocket:Java-WebSocket:1.5.7")
    implementation(fileTree(mapOf("dir" to rootProject.file("libs"), "include" to listOf("*.jar"))))

    // jME 3.10 requests older SaferAlloc artifacts. Upgrade the Java binding and its matching natives together.
    constraints {
        val saferAllocVersion = "0.0.12"
        implementation("org.ngengine:saferalloc:$saferAllocVersion")
        for (target in listOf("windows-x86_64", "windows-aarch64", "linux-x86_64", "linux-aarch64",
                "macos-x86_64", "macos-aarch64", "android", "ios")) {
            runtimeOnly("org.ngengine:saferalloc-natives-$target:$saferAllocVersion")
        }
    }
    // SaferAlloc 0.0.12 declares both bootstrap modules compileOnly.
    val nativeBootstrapVersion = "0.1.5"
    runtimeOnly("org.jmonkeyengine:native-loader:$nativeBootstrapVersion")
    runtimeOnly("org.jmonkeyengine:native-os:$nativeBootstrapVersion")
}
