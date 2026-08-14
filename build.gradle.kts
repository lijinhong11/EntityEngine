plugins {
    java
    id("xyz.jpenilla.run-paper") version "3.0.2"
}

group = "io.github.lijinhong11"
version = "1.0-SNAPSHOT"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public")
    maven("https://jitpack.io")
    maven("https://mvn.lumine.io/repository/maven-public/")
}

dependencies {
    compileOnly("io.papermc.paper:paper-api:[26.1.build.+, 26.2)")
    compileOnly("io.github.lijinhong11:MittelLib:1.2.5")
    compileOnly("com.github.retrooper.packetevents:packetevents-spigot:2.13.0")
    compileOnly("dev.jorel:commandapi-bukkit-core:12.0.0")
    compileOnly("io.lumine:Mythic-Dist:5.13.0")
}

val targetJavaVersion = 25

java {
    val javaVersion = JavaVersion.toVersion(targetJavaVersion)
    sourceCompatibility = javaVersion
    targetCompatibility = javaVersion

    toolchain {
        languageVersion = JavaLanguageVersion.of(targetJavaVersion)
    }
}

tasks.runServer {
    minecraftVersion("26.1.2")

    downloadPlugins {
        hangar("CommandAPI", "12.0.0")
        modrinth("packetevents", "2.13.0+spigot")
    }
}

tasks.withType(xyz.jpenilla.runtask.task.AbstractRun::class) {
    javaLauncher = javaToolchains.launcherFor {
        languageVersion = JavaLanguageVersion.of(targetJavaVersion)
    }
}

tasks.processResources {
    filesMatching("plugin.yml") {
        expand(mapOf(Pair("version", project.version)))
    }
}
