// Toolchain versions follow the public nea89o/Forge1.8.9Template (without mixins or shading).
plugins {
    java
    id("gg.essential.loom") version "0.10.0.+"
    id("dev.architectury.architectury-pack200") version "0.1.3"
}

version = "0.3.1"
group = "dev.nexora"
base { archivesName.set("nexora-forge-1.8.9") }

java { toolchain.languageVersion.set(JavaLanguageVersion.of(8)) }

loom {
    forge { pack200Provider.set(dev.architectury.pack200.java.Pack200Adapter()) }
}

repositories { mavenCentral() }

dependencies {
    minecraft("com.mojang:minecraft:1.8.9")
    mappings("de.oceanlabs.mcp:mcp_stable:22-1.8.9")
    forge("net.minecraftforge:forge:1.8.9-11.15.1.2318-1.8.9")
}

// Shared, version-independent code. Gson comes from Minecraft itself.
sourceSets.main { java.srcDir("../../core/src/main/java") }

tasks.withType<JavaCompile> { options.encoding = "UTF-8" }

tasks.processResources {
    inputs.property("version", project.version)
    filesMatching("mcmod.info") { expand("version" to project.version) }
}
