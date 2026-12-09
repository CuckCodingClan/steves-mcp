// Applied Energistics 2 19.2.17 (the version ATM10 8.1 ships) and GuideME 21.1.17, which AE2 needs at runtime.
// Both coordinates were checked on cursemaven.com: the GuideME jar is byte-identical to guideme-21.1.17.jar
// from the ATM10 server pack. The full AE2 jar contains appeng.api.* and the internal classes the reader uses.
repositories {
    maven("https://cursemaven.com") {
        content { includeGroup("curse.maven") }
    }
}

dependencies {
    "compileOnly"("curse.maven:ae2-223794:7027323")
    "compileOnly"("curse.maven:guideme-1173950:8420861")
    // the dev server and the GameTest server need both mods
    "localRuntime"("curse.maven:ae2-223794:7027323")
    "localRuntime"("curse.maven:guideme-1173950:8420861")
}
