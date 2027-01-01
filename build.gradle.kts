import org.jetbrains.kotlin.gradle.tasks.KotlinCompile

plugins {
    id("org.springframework.boot") version "3.3.0"
    id("io.spring.dependency-management") version "1.1.5"
    kotlin("jvm") version "1.9.25"
    kotlin("plugin.spring") version "1.9.25"
    kotlin("plugin.jpa") version "1.9.25"
}

group = "com.aember"
version = "0.0.1-SNAPSHOT"

java {
    sourceCompatibility = JavaVersion.VERSION_21
}

repositories {
    mavenCentral()
}

dependencies {
    implementation("org.springframework.boot:spring-boot-starter-web")
    implementation("org.springframework.boot:spring-boot-starter-data-jpa")
    implementation("org.springframework.boot:spring-boot-starter-validation")
    implementation("com.fasterxml.jackson.module:jackson-module-kotlin")
    implementation("org.flywaydb:flyway-core")
    implementation("org.flywaydb:flyway-database-postgresql")
    implementation("org.postgresql:postgresql")
    implementation("org.jetbrains.kotlin:kotlin-reflect")

    testImplementation("org.springframework.boot:spring-boot-starter-test")
    testImplementation("org.testcontainers:postgresql")
    testImplementation("org.testcontainers:junit-jupiter")
    testImplementation("io.zonky.test:embedded-postgres:2.0.7")
    testImplementation("org.assertj:assertj-core")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
}

dependencyManagement {
    imports {
        mavenBom("org.testcontainers:testcontainers-bom:1.19.8")
    }
}

tasks.withType<KotlinCompile> {
    kotlinOptions {
        freeCompilerArgs += "-Xjsr305=strict"
        jvmTarget = "21"
    }
}

tasks.withType<Test> {
    useJUnitPlatform()
}

// The Python tests of tools/ run with `./gradlew test` (and so with `build`), also when a Kotlin test fails.
val toolTests by tasks.registering(Exec::class) {
    group = "verification"
    description = "Runs the Python tests of the tools/ scripts (tools/tests)."
    environment("PYTHONDONTWRITEBYTECODE", "1")
    commandLine("python3", "-m", "unittest", "discover", "-b", "-s", "tools/tests")
}

tasks.named<Test>("test") {
    finalizedBy(toolTests)
}

// bootRun's default "optimized launch" adds -XX:TieredStopAtLevel=1, which turns off the C2 compiler. The app
// runs long simulation batches (ladders, A/Bs, probes), so a fast start is not worth half the throughput.
tasks.withType<org.springframework.boot.gradle.tasks.run.BootRun> {
    optimizedLaunch.set(false)
}

// Phase 4 spec drift check: fails when keyteki card files / pack / overrides / spec
// sources changed since the inventory was generated. Kept out of `check` because CI
// environments may not carry the keyteki checkout; run it explicitly (or in CI jobs
// that mount the repo).
tasks.register<Exec>("specDriftCheck") {
    group = "verification"
    description = "Fails if keyteki sources drifted since docs/fidelity/*-inventory.csv was generated."
    commandLine(
        "sh", "-c",
        "python3 tools/fidelity-inventory.py --check-drift && python3 tools/fidelity-inventory.py --set aoa --check-drift && python3 tools/fidelity-inventory.py --set wc --check-drift && python3 tools/fidelity-inventory.py --set mm --check-drift"
    )
}

// Deletes old simulation batches under .simulations/, keeping the newest batches that
// produced a fidelity report for each current deck pool (default 5; -PsimKeep=N to change).
// Runs of a retired pool composition are deleted. The pools/ directory and the kept
// batches' files are never modified. -PsimDryRun=true only prints, -PsimIds adds batch ids.
tasks.register<Exec>("cleanSimulations") {
    group = "maintenance"
    description = "Deletes old .simulations/ batches, keeping the newest ones with a fidelity report per current pool."
    doFirst {
        val keep = (findProperty("simKeep") as String?) ?: "5"
        val dryRun = (findProperty("simDryRun") as String?)?.toBooleanStrictOrNull() ?: false
        commandLine(
            "python3", "tools/clean-simulations.py",
            "--keep", keep,
            "--root", layout.projectDirectory.dir(".simulations").toString(),
            *(if (dryRun) arrayOf("--dry-run") else emptyArray()),
            *(if (hasProperty("simIds")) arrayOf("--ids") else emptyArray())
        )
    }
}
