// Mekanism (full jar: the tools read common.* classes such as tiles, QIO and multiblocks).
// Do NOT add Applied Mekanistics here: it declares itself incompatible with this setup.
repositories {
    maven("https://modmaven.dev/") {
        content { includeGroup("mekanism") }
    }
}

dependencies {
    "compileOnly"("mekanism:Mekanism:1.21.1-10.7.19.85")
    "localRuntime"("mekanism:Mekanism:1.21.1-10.7.19.85")
}
