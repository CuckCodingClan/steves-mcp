// Containers group (always on, capabilities only) needs no mod. The backpacks group compiles against Sophisticated
// Backpacks/Core and Curios (the Curios api is also used by world's CuriosSlots); Sophisticated Storage and (for GameTests) Functional Storage + Titanium run locally.
// Versions are the ones ATM10 8.1 ships; see research/storage-mods.md section 6 (file ids UNVERIFIED).
repositories {
    maven("https://www.cursemaven.com") { content { includeGroup("curse.maven") } }
    maven("https://maven.theillusivec4.top/") { content { includeGroup("top.theillusivec4.curios") } }
}

dependencies {
    "compileOnly"("curse.maven:sophisticatedcore-618298:8705083")
    "compileOnly"("curse.maven:sophisticatedbackpacks-422301:8687841")
    "compileOnly"("top.theillusivec4.curios:curios-neoforge:9.5.1+1.21.1:api")

    "localRuntime"("curse.maven:sophisticatedcore-618298:8705083")
    "localRuntime"("curse.maven:sophisticatedbackpacks-422301:8687841")
    "localRuntime"("curse.maven:sophisticatedstorage-619320:8687896")
    "localRuntime"("top.theillusivec4.curios:curios-neoforge:9.5.1+1.21.1")
}
