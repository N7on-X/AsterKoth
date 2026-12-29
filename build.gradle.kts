plugins {
    java
    id("com.gradleup.shadow") version "9.0.0-beta4"
}

group = property("group") as String
// Released builds are numbered, so servers can tell which one is newer.
version = (property("version") as String) + (System.getenv("BUILD_NUMBER")?.let { "-b$it" } ?: "")

java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(21))
    }
}

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://jitpack.io") {
        content { includeGroup("com.github.MilkBowl") }
    }
    maven("https://repo.extendedclip.com/releases/") {
        content { includeGroup("me.clip") }
    }
}

dependencies {
    // Compiled against the oldest API we rely on so newer servers keep working.
    compileOnly("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    compileOnly("com.github.MilkBowl:VaultAPI:1.7.1") { isTransitive = false }
    compileOnly("me.clip:placeholderapi:2.11.6") { isTransitive = false }

    implementation("com.zaxxer:HikariCP:6.3.3")
    implementation("fr.mrmicky:fastboard:2.2.2")

    testImplementation("io.papermc.paper:paper-api:1.21.4-R0.1-SNAPSHOT")
    testImplementation("org.junit.jupiter:junit-jupiter:5.11.4")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

tasks {
    shadowJar {
        archiveClassifier.set("")
        val libs = "io.github.n7onx.asterkoth.libs"
        relocate("com.zaxxer.hikari", "$libs.hikari")
        relocate("fr.mrmicky.fastboard", "$libs.fastboard")
        // Paper already ships slf4j.
        exclude("org/slf4j/**")
        mergeServiceFiles()
    }

    // The plain jar has no libraries in it and would only confuse people.
    jar {
        enabled = false
    }

    processResources {
        val props = mapOf(
            "version" to project.version,
            "description" to (project.property("description") as String)
        )
        inputs.properties(props)
        filesMatching("paper-plugin.yml") {
            expand(props)
        }
    }

    build {
        dependsOn(shadowJar)
    }

    test {
        useJUnitPlatform()
    }

    compileJava {
        options.encoding = "UTF-8"
        options.compilerArgs.addAll(listOf("-parameters", "-Xlint:deprecation"))
    }
}
