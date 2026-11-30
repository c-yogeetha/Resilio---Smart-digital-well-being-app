plugins {
    kotlin("jvm") version "2.2.10"
    `maven-publish`
}

group = "com.resilio.ml"
version = "1.0.0"

kotlin {
    jvmToolchain(17)
}

java {
    withSourcesJar()
}

dependencies {
    testImplementation("junit:junit:4.13.2")
}

tasks.withType<Jar>().configureEach {
    isPreserveFileTimestamps = false
    isReproducibleFileOrder = true
}

tasks.jar {
    manifest {
        attributes(
            "Implementation-Title" to "Resilio Plan A Kotlin Inference",
            "Implementation-Version" to project.version,
        )
    }
}

tasks.test {
    useJUnit()
}

publishing {
    publications {
        create<MavenPublication>("kotlinInference") {
            from(components["java"])
            artifactId = "resilio-plan-a-kotlin-inference"

            pom {
                name = "Resilio Plan A Kotlin Inference"
                description =
                    "Experimental pure Kotlin reproduction of the synthetic Plan A stress-level pipeline."
            }
        }
    }
    repositories {
        maven {
            name = "buildDirectory"
            url = uri(layout.buildDirectory.dir("repository"))
        }
    }
}
