plugins {
    /*
        Applies the Kotlin JVM plugin (provided by JetBrains, not Gradle):
        - Configures the Kotlin compiler for the JVM platform
        - Enables Gradle tasks like `compileKotlin` and `compileTestKotlin`
        - Automatically downloads and applies the Kotlin Gradle Plugin via the Gradle Plugin Portal
        - Note: This does *not* include the Kotlin runtime (stdlib); it must be added explicitly via `dependencies`
    */
    kotlin("jvm") version "1.9.20"

    /*
        Applies the Spring Boot plugin:
        - The version here (3.4.4) determines the Spring Boot version used in the project
        - Provides tasks like `bootRun`, `bootJar`, and `buildInfo`
        - Automatically configures the classpath and enables Spring Boot-specific features
    */
    id("org.springframework.boot") version "3.4.4"

    /*
        Applies the Spring Dependency Management plugin:
        - The version here (1.1.7) refers to this plugin itself — it is independent of the Spring Boot version
        - It enables BOM support (Bill of Materials) and allows us to manage dependency versions consistently
        - The actual Spring Boot version used comes from the `org.springframework.boot` plugin above
    */
    id("io.spring.dependency-management") version "1.1.7"

    /*
        Applies the built-in 'application' plugin:
        - Comes from the Gradle core plugin set (no extra dependency required)
        - Enables running JVM applications by configuring tasks like `run` and `startScripts`
        - Lets you define the application's entry point via the `mainClass` property
    */
    application // Allows us to define a main class and run the app

    id("org.flywaydb.flyway") version "11.4.0"
}

buildscript {
    dependencies {
        classpath("org.postgresql:postgresql:42.7.3")
        classpath("org.flywaydb:flyway-database-postgresql:10.20.1")
    }
}

repositories {
    mavenCentral()
}

dependencies {
    /*
        Declares a dependency on the Kotlin Standard Library (kotlin-stdlib):
        - Provides core Kotlin features:
            • Extension functions (e.g., for collections, strings, I/O)
            • Null-safety support (e.g., safe calls, Elvis operator)
            • Functional programming tools (e.g., map, filter, fold)
            • Data manipulation utilities (e.g., Pair, Triple, ranges)
            • Core platform types (e.g., Result, Regex, lazy, requireNotNull)
        - The `kotlin("stdlib")` syntax is a helper provided by the Kotlin Gradle Plugin
            • Resolves to 'org.jetbrains.kotlin:kotlin-stdlib:<plugin-version>'
            • Keeps your stdlib version aligned with the Kotlin compiler version
    */
    implementation(kotlin("stdlib"))

    /*
        Declares Kotlin's platform-agnostic test library:
        - Provides unified test annotations and assertions across platforms
        - Delegates to the appropriate backend (e.g., JUnit on JVM)
        - By default, adds 'kotlin-test' which integrates with the default test engine

        ⚠️ Note:
        - This abstraction is useful for small or multiplatform projects, but often insufficient for real-world JVM applications
        - It lacks support for richer test features (e.g., parameterized tests, advanced lifecycle hooks)
        - Libraries like `JUnitParams`, `Mockito`, or `AssertJ` must be added explicitly
        - Most real-world projects bypass this abstraction and depend directly on JUnit or other testing libraries for full control
    */
    testImplementation(kotlin("test"))

    /*
        Adds Spring MVC support with embedded Tomcat server:
        - Enables building REST APIs and serving web content
        - Includes Jackson for JSON serialization
        - Adds validation support (via Hibernate Validator)
        - Starts an embedded HTTP server (Tomcat by default)
    */
    implementation("org.springframework.boot:spring-boot-starter-web")

    /*
        Adds testing support for Spring Boot applications:
        - Includes JUnit 5 (via junit-jupiter)
        - Provides mocking tools (Mockito)
        - Adds fluent assertions (AssertJ)
        - Enables Spring-specific test features (e.g., @SpringBootTest)
    */
    testImplementation("org.springframework.boot:spring-boot-starter-test")

    implementation("org.jetbrains.kotlin:kotlin-reflect")
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")

    testImplementation("org.testcontainers:junit-jupiter:1.20.4")
    testImplementation("org.testcontainers:postgresql:1.20.4")

    testImplementation("com.github.gavlyukovskiy:p6spy-spring-boot-starter:1.12.0")
    testImplementation("com.github.gavlyukovskiy:datasource-proxy-spring-boot-starter:1.12.0")

    runtimeOnly("org.postgresql:postgresql")
}

application {
    mainClass.set("com.example.workshop.jpa.ApplicationKt") // Tells Gradle the main entry point
}

flyway {
    url = "jdbc:postgresql://localhost:5432/kotlin-gradle-step-by-step"
    user = "user"
    schemas = arrayOf("public")
    locations = arrayOf("classpath:db/migration")
}

tasks.test {
    systemProperty("java.util.logging.config.file", "src/test/resources/jul.properties")
    forkEvery = 1

    useJUnitPlatform()
}