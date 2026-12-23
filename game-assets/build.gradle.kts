plugins {
    `java-library`
}
java {
    toolchain.languageVersion.set(JavaLanguageVersion.of(25))
}
tasks.withType<JavaCompile>().configureEach { options.release.set(21) }
sourceSets.main {
    resources.setSrcDirs(listOf(file("src/main/assets")))
}
