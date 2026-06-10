package dev.invisiblespiders.havenvault.plugin;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.assertj.core.api.Assertions.assertThat;

class ProjectStructureTest {

    @Test
    void expectedModulesExist() {
        assertThat(Files.exists(Path.of("..", "havenvault-api", "build.gradle.kts"))).isTrue();
        assertThat(Files.exists(Path.of("build.gradle.kts"))).isTrue();
    }
}
