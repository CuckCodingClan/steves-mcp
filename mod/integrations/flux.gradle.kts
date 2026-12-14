// Flux Networks 8.0.0 (flux_list_networks, flux_network_info). CurseMaven file 6089446 is byte-identical to
// the pack's FluxNetworks-1.21.1-8.0.0.jar (SHA-1 183342f454428084748f2784c8efd748664a9f9c).
repositories {
    maven("https://cursemaven.com") {
        content { includeGroup("curse.maven") }
    }
}

dependencies {
    "compileOnly"("curse.maven:flux-networks-248020:6089446")
    "localRuntime"("curse.maven:flux-networks-248020:6089446")
}
