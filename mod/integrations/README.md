# Integration build scripts

Every `*.gradle.kts` file in this directory is applied to the `mod` project by `mod/build.gradle.kts`, in
alphabetical order. An integration (AE2, Refined Storage, ...) puts its Maven repository and its dependencies
here, in its own file, so nobody edits `mod/build.gradle.kts` to add one. Name the file after the mod, for
example `ae2.gradle.kts`.

```kotlin
// mod/integrations/ae2.gradle.kts
repositories {
    maven("https://modmaven.dev/")
}

dependencies {
    // compile against the mod, do not bundle it
    "compileOnly"("appeng:appliedenergistics2:19.2.0")
    // put the mod on the dev runs (server, gameTestServer); not published
    "localRuntime"("appeng:appliedenergistics2:19.2.0")
}
```

Rules:

- Inside an applied script the Kotlin DSL accessors (`compileOnly(...)`, `localRuntime(...)`) do not exist. Use the
  string form `"compileOnly"(...)` inside `dependencies { }`, and `repositories { maven("...") }`.
- `compileOnly` is for the compile classpath. `localRuntime` is ModDevGradle 2.x's configuration for runtime-only
  dependencies that are added to the runs but not published. Unverified for 2.0.148 here (nothing was built);
  if Gradle says it does not know `localRuntime`, check the ModDevGradle docs.
- Declare the mod as an optional dependency in `src/main/resources/META-INF/neoforge.mods.toml` (see the comment
  there), and register the integration in `Integrations.java`.
- Only put what this one integration needs. Do not change shared configuration.
