package dev.invisiblespiders.havenvault.plugin;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectStructureTest {

    private static final Path ROOT = Path.of("..").toAbsolutePath().normalize();
    private static final Path PLUGIN_ROOT = Path.of("").toAbsolutePath().normalize();
    private static final String MAIN_CLASS = "dev.invisiblespiders.havenvault.plugin.HavenVaultPlugin";

    @Test
    void settingsDeclareExpectedGradleModules() throws IOException {
        String settings = Files.readString(ROOT.resolve("settings.gradle.kts"));

        assertThat(settings).contains("rootProject.name = \"HavenVault\"");
        assertThat(settings).contains("include(\"havenvault-api\", \"havenvault-plugin\")");
        assertThat(ROOT.resolve("havenvault-api/build.gradle.kts")).isRegularFile();
        assertThat(ROOT.resolve("havenvault-plugin/build.gradle.kts")).isRegularFile();
    }

    @Test
    void mavenLocalIsOptInForDependencyResolution() throws IOException {
        String settings = Files.readString(ROOT.resolve("settings.gradle.kts"));

        assertThat(settings).contains("useMavenLocal");
        assertThat(settings).doesNotContain("repositories {\r\n        mavenLocal()");
        assertThat(settings).doesNotContain("repositories {\n        mavenLocal()");
        assertThat(settings).doesNotContain("repo.codemc.io");
        assertThat(settings).doesNotContain(".orElse(\"\")");
        assertThat(settings).contains("GitHub Packages credentials");
    }

    @Test
    void pluginDescriptorTargetsExistingMainClass() throws IOException {
        Path pluginDescriptor = PLUGIN_ROOT.resolve("src/main/resources/plugin.yml");
        assertThat(pluginDescriptor).isRegularFile();

        String pluginYml = Files.readString(pluginDescriptor);
        assertThat(pluginYml).contains("name: HavenVault");
        assertThat(pluginYml).contains("version: ${version}");
        assertThat(pluginYml).contains("main: " + MAIN_CLASS);

        Path mainClassSource = PLUGIN_ROOT.resolve("src/main/java")
            .resolve(MAIN_CLASS.replace('.', '/') + ".java");
        assertThat(mainClassSource).isRegularFile();

        String source = Files.readString(mainClassSource);
        assertThat(source).contains("extends JavaPlugin");
        assertThat(source).contains("class HavenVaultPlugin");
    }

    @Test
    void shadowJarBuildValidatesDeployablePluginContents() throws IOException {
        String build = Files.readString(PLUGIN_ROOT.resolve("build.gradle.kts"));

        assertThat(build).contains("tasks.shadowJar");
        assertThat(build).contains("verifyPluginArtifact");
        assertThat(build).contains("plugin.yml");
        assertThat(build).contains("pluginMainClass.replace('.', '/') + \".class\"");
        assertThat(build).contains("dependsOn(verifyPluginArtifact)");
    }
}
