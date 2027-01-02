plugins {
    java
}

group = "dev.kestrel"
version = "3.2.0"

repositories {
    mavenCentral()
    maven("https://repo.papermc.io/repository/maven-public/")
    maven("https://repo.dmulloy2.net/repository/public/")
    maven("https://jitpack.io")
}

dependencies {
    implementation("org.mozilla:rhino:1.9.3")
    compileOnly("io.papermc.paper:paper-api:1.20.1-R0.1-SNAPSHOT")
    compileOnly("com.comphenix.protocol:ProtocolLib:5.3.0")
    compileOnly("org.jetbrains:annotations:24.1.0")
    testImplementation("org.junit.jupiter:junit-jupiter:5.10.2")
    testImplementation("io.papermc.paper:paper-api:1.20.1-R0.1-SNAPSHOT") { isTransitive = false }
    testImplementation("org.yaml:snakeyaml:2.0")
    testImplementation("com.google.guava:guava:31.1-jre") { isTransitive = false }
    testImplementation("com.github.seeseemelk:MockBukkit-v1.20:3.40.0")
}

tasks.withType<JavaCompile> {
    options.encoding = "UTF-8"
    options.release = 17
}

tasks.test {
    useJUnitPlatform()
}

tasks.jar {
    archiveFileName = "KestrelAC-${version}.jar"
    from({
        configurations.runtimeClasspath.get()
            .filter { it.name.startsWith("rhino-") }
            .map { if (it.isDirectory) it else zipTree(it) }
    }) {
        exclude("META-INF/*.SF", "META-INF/*.DSA", "META-INF/*.RSA", "META-INF/MANIFEST.MF")
        exclude("META-INF/versions/**")
        exclude("module-info.class")
    }
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}

tasks.processResources {
    val pluginVersion = version.toString()
    filesMatching("plugin.yml") {
        expand(mapOf("version" to pluginVersion))
    }
}

tasks.register<JavaCompile>("compileExampleModule") {
    source = fileTree("examples/module-example/src")
    classpath = sourceSets["main"].compileClasspath + files(tasks.jar.get().archiveFile.get().asFile)
    destinationDirectory.set(layout.buildDirectory.dir("example-module/classes"))
    options.encoding = "UTF-8"
    options.release.set(17)
}

tasks.register<Jar>("exampleModuleJar") {
    dependsOn("compileExampleModule")
    from(layout.buildDirectory.dir("example-module/classes"))
    from("examples/module-example/resources")
    archiveFileName.set("KestrelAC-ExampleModule.jar")
    destinationDirectory.set(file("examples/module-example/build"))
    duplicatesStrategy = DuplicatesStrategy.EXCLUDE
}
