plugins {
    `java-library`
    id("com.gradleup.shadow") version "8.3.1"
}

dependencies {
    api(project(":havenvault-api"))

    compileOnly("io.papermc.paper:paper-api:26.1.2.build.69-stable")
    compileOnly("dev.invisiblespiders.haven:haven-api:1.0.0")

    testImplementation(project(":havenvault-api"))
    testImplementation("org.junit.jupiter:junit-jupiter:5.12.2")
    testImplementation("org.assertj:assertj-core:3.27.3")
    testImplementation("org.mockito:mockito-core:5.18.0")
    testImplementation("io.papermc.paper:paper-api:26.1.2.build.69-stable")
    testImplementation("dev.invisiblespiders.haven:haven-api:1.0.0")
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

tasks.build {
    dependsOn(tasks.shadowJar)
}
