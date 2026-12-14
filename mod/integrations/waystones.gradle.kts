// Waystones 21.1.41 and its required library Balm 21.0.65, the versions ATM10 8.1 ships. CurseMaven ids from the
// pack's client manifest (waystones 245755/8645538, balm 531761/8645517); both downloads are byte-identical to the
// pack jars (SHA-1 ce8f1760... and 69e0b3b6...). Source read at tag v21.1.41 of TwelveIterations/Waystones.
// Waystones bundles kuma-api by jar-in-jar, so the dev runs get it without an extra line.
repositories {
    maven("https://www.cursemaven.com") { content { includeGroup("curse.maven") } }
}

dependencies {
    "compileOnly"("curse.maven:waystones-245755:8645538")
    "compileOnly"("curse.maven:balm-531761:8645517")

    // for the dev runs (server, gameTestServer); not published
    "localRuntime"("curse.maven:waystones-245755:8645538")
    "localRuntime"("curse.maven:balm-531761:8645517")
}
