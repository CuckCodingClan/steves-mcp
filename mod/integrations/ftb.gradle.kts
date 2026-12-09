// FTB Teams, FTB Chunks and FTB Quests (and what they need: FTB Library, Architectury).
// Versions are the ones ATM10 8.1 ships.
repositories {
    maven("https://maven.ftb.dev/releases") {
        content { includeGroup("dev.ftb.mods") }
    }
    maven("https://maven.architectury.dev") {
        content { includeGroup("dev.architectury") }
    }
}

dependencies {
    "compileOnly"("dev.ftb.mods:ftb-library-neoforge:2101.1.35")
    "compileOnly"("dev.ftb.mods:ftb-teams-neoforge:2101.1.11")
    "compileOnly"("dev.ftb.mods:ftb-chunks-neoforge:2101.1.21")
    "compileOnly"("dev.ftb.mods:ftb-quests-neoforge:2101.1.34")
    "compileOnly"("dev.architectury:architectury-neoforge:13.0.11")

    // for the dev runs (server, gameTestServer); not published
    "localRuntime"("dev.ftb.mods:ftb-library-neoforge:2101.1.35")
    "localRuntime"("dev.ftb.mods:ftb-teams-neoforge:2101.1.11")
    "localRuntime"("dev.ftb.mods:ftb-chunks-neoforge:2101.1.21")
    "localRuntime"("dev.ftb.mods:ftb-quests-neoforge:2101.1.34")
    "localRuntime"("dev.architectury:architectury-neoforge:13.0.11")
}
