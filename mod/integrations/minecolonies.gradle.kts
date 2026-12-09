// MineColonies (GPL-3.0): only its public API is called, nothing is copied. Versions: the ones ATM10 8.1 ships
// (minecolonies, structurize, blockui, domum-ornamentum, multipiston). Each POM URL was checked to resolve.
repositories {
    maven("https://ldtteam.jfrog.io/ldtteam/modding") {
        content { includeGroup("com.ldtteam") }
    }
}

dependencies {
    // MineColonies' signatures mention types of the other four, so they must be on the compile classpath too.
    "compileOnly"("com.ldtteam:minecolonies:1.1.1374-1.21.1-snapshot")
    "compileOnly"("com.ldtteam:structurize:1.0.832-1.21.1-snapshot")
    "compileOnly"("com.ldtteam:blockui:1.0.211-1.21.1-snapshot")
    "compileOnly"("com.ldtteam:domum-ornamentum:1.0.234-snapshot")
    "compileOnly"("com.ldtteam:multipiston:1.2.58-1.21.1")

    "localRuntime"("com.ldtteam:minecolonies:1.1.1374-1.21.1-snapshot")
    "localRuntime"("com.ldtteam:structurize:1.0.832-1.21.1-snapshot")
    "localRuntime"("com.ldtteam:blockui:1.0.211-1.21.1-snapshot")
    "localRuntime"("com.ldtteam:domum-ornamentum:1.0.234-snapshot")
    "localRuntime"("com.ldtteam:multipiston:1.2.58-1.21.1")
}
