import java.util.zip.ZipFile

plugins {
    `java-library`
    id("com.gradleup.shadow") version "8.3.6"
}

val pluginMainClass = "dev.invisiblespiders.havenvault.plugin.HavenVaultPlugin"

dependencies {
    api(project(":havenvault-api"))

    implementation("com.google.code.gson:gson:2.11.0")

    compileOnly("io.papermc.paper:paper-api:26.1.2.build.69-stable")
    compileOnly("dev.invisiblespiders.haven:haven-api:1.0.2")
    compileOnly("com.nick:landclaims-api:1.7.0-SNAPSHOT")

    testImplementation(project(":havenvault-api"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
    testImplementation("org.mockito:mockito-core:5.18.0")
    testImplementation("io.papermc.paper:paper-api:26.1.2.build.69-stable")
    testImplementation("dev.invisiblespiders.haven:haven-api:1.0.2")
    testImplementation("com.nick:landclaims-api:1.7.0-SNAPSHOT")
    testRuntimeOnly("org.xerial:sqlite-jdbc:3.49.1.0")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand("version" to project.version)
    }
}

tasks.jar {
    enabled = false
}

tasks.shadowJar {
    archiveBaseName.set("HavenVault")
    archiveVersion.set(project.version.toString())
    archiveClassifier.set("")

}

val verifyPluginArtifact by tasks.registering {
    val shadowArchive = tasks.shadowJar.flatMap { it.archiveFile }
    dependsOn(tasks.shadowJar)
    inputs.file(shadowArchive)

    doLast {
        val expectedMainClass = pluginMainClass.replace('.', '/') + ".class"

        ZipFile(shadowArchive.get().asFile).use { jar ->
            check(jar.getEntry("plugin.yml") != null) {
                "Deployable plugin jar is missing plugin.yml"
            }
            check(jar.getEntry(expectedMainClass) != null) {
                "Deployable plugin jar is missing $expectedMainClass"
            }
        }
    }
}

tasks.build {
    dependsOn(verifyPluginArtifact)
}
