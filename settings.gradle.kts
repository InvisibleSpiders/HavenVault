pluginManagement {
    repositories {
        gradlePluginPortal()
        maven("https://repo.papermc.io/repository/maven-public/")
    }
}

dependencyResolutionManagement {
    repositoriesMode.set(RepositoriesMode.FAIL_ON_PROJECT_REPOS)
    repositories {
        val useMavenLocal = providers.gradleProperty("useMavenLocal")
            .orElse(providers.environmentVariable("HAVENVAULT_USE_MAVEN_LOCAL"))
            .map(String::toBoolean)
            .getOrElse(false)

        // Keep local development explicit so stale local artifacts cannot mask GitHub Packages access.
        if (useMavenLocal) {
            mavenLocal()
        }

        mavenCentral()
        maven("https://repo.papermc.io/repository/maven-public/")
        maven("https://maven.pkg.github.com/InvisibleSpiders/HavenCore") {
            credentials {
                username = providers.gradleProperty("gpr.user")
                    .orElse(providers.environmentVariable("GITHUB_ACTOR"))
                    .orElse("InvisibleSpiders")
                    .get()
                val githubPackagesPassword = providers.gradleProperty("gpr.key")
                    .orElse(providers.environmentVariable("GITHUB_TOKEN"))
                    .orNull
                if (githubPackagesPassword.isNullOrBlank() && !useMavenLocal) {
                    throw GradleException(
                        "GitHub Packages credentials are required to resolve HavenCore. " +
                            "Set GITHUB_TOKEN or gpr.key, or use -PuseMavenLocal=true for local development."
                    )
                }
                if (!githubPackagesPassword.isNullOrBlank()) {
                    password = githubPackagesPassword
                }
            }
        }
    }
}

rootProject.name = "HavenVault"
include("havenvault-api", "havenvault-plugin")
