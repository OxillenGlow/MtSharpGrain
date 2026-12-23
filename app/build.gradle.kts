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

}
