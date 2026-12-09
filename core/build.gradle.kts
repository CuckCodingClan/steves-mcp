dependencies {
    api(libs.mcp.sdk)

    // The MCP SDK pulls an older Jackson with open advisories; the constraint is `api` so the
    // shaded mod jar gets the fixed version too.
    constraints {
        api(libs.jackson.core)
        api(libs.jackson.databind)
    }

    // The SDK's Streamable HTTP server transport is a servlet (Jakarta Servlet 6.1): Jetty 12.1 EE11.
    // `implementation`, so Jetty does not leak into the compile classpath of `mod`.
    implementation(libs.jetty.servlet)

    testImplementation(platform(libs.junit.bom))
    testImplementation("org.junit.jupiter:junit-jupiter")
    testRuntimeOnly("org.junit.platform:junit-platform-launcher")
    testRuntimeOnly(libs.slf4j.simple)
}

// The mod version, readable at runtime next to the class (shaded jars carry it too).
val versionResource = tasks.register<WriteProperties>("versionResource") {
    destinationFile.set(layout.buildDirectory.file("generated/version.properties"))
    property("version", project.version.toString())
}

tasks.processResources {
    from(versionResource) {
        into("dev/ccc/stevesmcp/core")
    }
}
