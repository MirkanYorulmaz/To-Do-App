// Mindestversionen für Bibliotheken, die Android-Plugin, Lint und Tests in veralteter Fassung mitbringen.
// Sie stecken nicht in der APK. Eine Zeile kann weg, sobald die Werkzeuge selbst so neu sind.
buildscript {
    val patched = listOf(
        "org.bouncycastle:bcprov-jdk18on:1.86",
        "org.bouncycastle:bcpkix-jdk18on:1.86",
        "org.bouncycastle:bcutil-jdk18on:1.86",
        "org.bitbucket.b_c:jose4j:0.9.6",
        "org.jdom:jdom2:2.0.6.1",
        "org.apache.commons:commons-lang3:3.18.0",
        "org.apache.httpcomponents:httpclient:4.5.14",
        "com.google.guava:guava:33.7.2-jre",
    )
    project.extra["patched"] = patched
    configurations.classpath { resolutionStrategy.force(*patched.toTypedArray()) }
}

plugins {
    id("com.android.application") version "9.5.3" apply false
    // Kotlin steckt seit AGP 9 im Android-Plugin; diese Zeile legt nur die Version fest.
    id("org.jetbrains.kotlin.android") version "2.4.21" apply false
    id("org.jetbrains.kotlin.plugin.compose") version "2.4.21" apply false
    id("com.google.devtools.ksp") version "2.3.16" apply false
}

val patched: List<String> by project.extra
subprojects {
    configurations.configureEach { resolutionStrategy.force(*patched.toTypedArray()) }
}
