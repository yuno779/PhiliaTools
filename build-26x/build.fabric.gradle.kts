@file:Suppress("UnstableApiUsage")

plugins {
    id("mod-plugin")
    id("maven-publish")
    id("net.fabricmc.fabric-loom")
    id("com.replaymod.preprocess")
}

version = fullProjectVersion
group = modMavenGroup

base {
    archivesName.set("$modArchivesBaseName-$mcVersion")
}

// 固定使用与目标 Minecraft 版本匹配的 Java 工具链（26.x 为 JDK 25），
// 避免宿主机 JDK 版本差异导致的编译问题。
java {
    toolchain {
        languageVersion.set(JavaLanguageVersion.of(javaVersion.majorVersion))
    }
}

repositories {
    fun strictMaven(url: String, vararg groups: String) = exclusiveContent {
        forRepository { maven(url) }
        filter {
            groups.forEach {
                includeGroupAndSubgroups(it)
                includeGroupAndSubgroups("$it.*")
            }
        }
    }
    strictMaven("https://maven.fabricmc.net")
    strictMaven("https://api.modrinth.com/maven", "maven.modrinth")
    // LPCTools is a soft dependency; only the 26.2 (old-API) jar is used at
    // compile time for the @Redirect/@Inject handler signatures. Runtime
    // presence is detected by MiniHudMixinPlugin, so 26.1/26.3 work too.
    flatDir { dirs(rootProject.file("libs")) }
}

// https://github.com/FabricMC/fabric-loader/issues/783
configurations.all {
    resolutionStrategy {
        force("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    }
}

// libs/ 目录被 .gitignore 忽略，因此从官方 Modrinth CDN 自动补齐编译期所需的 jar。
// 这样在干净 clone 后也能直接构建，无需手动放置依赖。
val lpcToolsJarName = "lpctools-0.5.4+mc26.2.jar"
val lpcToolsJar = rootProject.file("libs/$lpcToolsJarName")
if (!lpcToolsJar.exists()) {
    downloadDependencyMod(
        "https://cdn.modrinth.com/data/mogwUCSX/versions/PCAQutwt/LPCTools-0.5.4%2Bmc26.2.jar",
        lpcToolsJarName)
}

dependencies {
    minecraft("com.mojang:minecraft:$mcVersion")
    implementation("net.fabricmc:fabric-loader:$fabricLoaderVersion")
    implementation("maven.modrinth:malilib:$malilib")
    // 仅编译期使用：MiniHUD 的 mixin handler 需要精确类型签名，
    // 运行时由 mixin 插件检测，未安装 MiniHUD 时不会加载这些类。
    compileOnly("maven.modrinth:minihud:$minihud")
    // LPCTools quick-shulker mixins: compile-only bridge types (old API).
    // New-API mixins use string targets and need no compile-time class.
    compileOnly(files(lpcToolsJar))
    // 仅用于 runClient 中打开 masa 系配置界面做视觉验证，并非本模组的运行前置
    // 若 Modrinth maven 尚未同步该版本，可用 litematica_local 指向 libs 中的官方 jar，
    // 并在缺失时从官方 CDN 自动补齐。
    val litematicaLocal = project.findProperty("litematica_local")?.toString()
    if (litematicaLocal != null) {
        val localJar = rootProject.file("libs/$litematicaLocal")
        if (!localJar.exists()) {
            downloadDependencyMod(
                "https://cdn.modrinth.com/data/bEpr0Arc/versions/HY9kZb7x/litematica-fabric-26.4-0.30.0.jar",
                litematicaLocal)
        }
        implementation(files(localJar))
    } else {
        implementation("maven.modrinth:litematica:$litematica")
    }
}

loom {
    runs {
        named("client") {
            client()
            runDirectory.set(file("../../run/client"))
            jvmArguments.add("-Dmixin.debug.export=true")
            jvmArguments.add("-Dmixin.debug.countInjections=false")
            jvmArguments.add("-Dmixin.env.remapRefMap=true")
            programArguments.addAll("--width", "1280")
            programArguments.addAll("--height", "720")
            programArguments.addAll("--username", "MaLiLibUITest")
            generateRunConfig.set(true)
        }
    }
}

tasks {
    register<Copy>("buildAndCollect") {
        group = "build"
        dependsOn("build")
        delete(project.layout.buildDirectory.dir("libs"))
        from(jar.map { it.archiveFile })
        into(rootProject.layout.buildDirectory.dir("libs"))
    }
}

publishing {
    publications {
        create<MavenPublication>("mavenJava") {
            from(components["java"])
            artifactId = modId
            version = modVersion
        }
    }
    repositories {
        mavenLocal()
        maven {
            url = uri("$rootDir/publish")
        }
    }
}
