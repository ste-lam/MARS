plugins {
    // Apply the application plugin to add support for building a CLI application in Java.
    application
}

version = "4.6"

application {
    // Define the main class for the application.
    mainClass = "Mars"
}

dependencies {
    testImplementation(platform("org.junit:junit-bom:5.13.4"))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}


java {
    withJavadocJar()
    withSourcesJar()

    sourceCompatibility = JavaVersion.VERSION_1_8
    targetCompatibility = JavaVersion.VERSION_1_8
}

tasks.withType<JavaCompile>().configureEach {
    options.encoding = "UTF-8"
    options.release = 8
}

// the names of the parameters show up in the names of the parameterized tests
tasks.named<JavaCompile>("compileTestJava") {
    options.compilerArgs.add("-parameters")
}

tasks.withType<Javadoc>().configureEach {
    options.encoding = "UTF-8"
}

tasks.withType<Jar>().configureEach {
    manifest {
        attributes["Main-Class"] = application.mainClass
        attributes["Implementation-Title"] = project.name
        attributes["Implementation-Version"] = project.version
    }
}

// MARS finds external tools in a mars/tools directory next to the jar, as with the old Mars.jar
tasks.named<Jar>("jar") {
    manifest {
        attributes["Class-Path"] = "."
    }
}

// the runnable jar is also published as Mars.jar, as before; people download it directly
// and link to releases/latest/download/Mars.jar
val marsJar = tasks.register<Copy>("marsJar") {
    from(tasks.jar)
    into(layout.buildDirectory.dir("release"))
    rename { "Mars.jar" }
}

tasks.assemble {
    dependsOn(marsJar)
}

tasks.withType<Test>().configureEach {
    useJUnitPlatform()
}