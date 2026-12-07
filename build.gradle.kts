plugins {
    java
    id("org.springframework.boot") version "3.4.3"
    id("io.spring.dependency-management") version "1.1.7"
}

group = "com.example"
version = "0.0.1-SNAPSHOT"
description = "RAG search ported from Python to Spring Boot"

java {
    sourceCompatibility = JavaVersion.VERSION_17
    targetCompatibility = JavaVersion.VERSION_17
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    annotationProcessor("org.springframework.boot:spring-boot-configuration-processor")

    // Local MiniLM embeddings (same model family as Python sentence-transformers)
    implementation("dev.langchain4j:langchain4j-embeddings-all-minilm-l6-v2-q:0.36.2")

    // Document loaders
    implementation("org.apache.pdfbox:pdfbox:3.0.4")
    implementation("org.apache.poi:poi-ooxml:5.3.0")
    implementation("org.apache.poi:poi-scratchpad:5.3.0")
    implementation("com.fasterxml.jackson.core:jackson-databind")
    implementation("org.apache.commons:commons-csv:1.12.0")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
}

// Fast unit tests only. Tests tagged "eval" load the embedding model and (for generation evals)
// call the LLM, so they run via `./gradlew eval` instead.
tasks.test {
    useJUnitPlatform {
        excludeTags("eval")
    }
}

val evalTask = tasks.register<Test>("eval") {
    group = "verification"
    description = "Runs RAG evals (retrieval, generation, prompt-injection) tagged @Tag(\"eval\")."
    testClassesDirs = sourceSets.test.get().output.classesDirs
    classpath = sourceSets.test.get().runtimeClasspath
    useJUnitPlatform {
        includeTags("eval")
    }
    maxHeapSize = "1g"
    outputs.upToDateWhen { false }   // always re-run: results depend on data/, the model and the LLM
    doFirst { delete(layout.buildDirectory.file("eval/summary.md")) }
    finalizedBy("evalSummary")   // runs even when the eval fails, which is when you most want the table
    testLogging {
        showStandardStreams = true
        events("failed")
        exceptionFormat = org.gradle.api.tasks.testing.logging.TestExceptionFormat.FULL
    }
}

tasks.register("evalSummary") {
    group = "verification"
    description = "Prints the combined eval summary table written by the eval task."
    doLast {
        val summary = layout.buildDirectory.file("eval/summary.md").get().asFile
        if (summary.exists()) println("\n==== EVAL SUMMARY ====" + summary.readText())
    }
}

// DJL HuggingFace tokenizers 0.30.0+ ships no native library for Intel Macs (osx-x86_64).
// Pin 0.29.0 so in-JVM embeddings load on x86_64 macOS.
configurations.all {
    resolutionStrategy {
        force("ai.djl.huggingface:tokenizers:0.29.0")
    }
}