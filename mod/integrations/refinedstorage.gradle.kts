// Refined Storage 2.0.9 (NeoForge 1.21.1). The fat jar holds the API modules, the network implementation and the
// internal ItemResource/FluidResource; there is no separate neoforge-api artifact on this Maven.
repositories {
    maven("https://maven.creeperhost.net/") {
        content {
            includeGroup("com.refinedmods.refinedstorage")
        }
    }
}

dependencies {
    "compileOnly"("com.refinedmods.refinedstorage:refinedstorage-neoforge:2.0.9")
    // on the dev runs (server, gameTestServer), not published
    "localRuntime"("com.refinedmods.refinedstorage:refinedstorage-neoforge:2.0.9")
}
