# Verification status
| Item | State |
|---|---|
| Mod compiles | NOT VERIFIED (no Maven access where it was written) |
| Launcher compiles | NOT VERIFIED (no .NET SDK where it was written) |
| Launch with VulkanMod instance | NOT TESTED |
| Version strings | resolved at build time by scripts/resolve-versions.py; Loom `1.14-SNAPSHOT` and Gradle `8.14.3` are from docs/search, not machine-checked |
| 1.21.11 input API (`Click`, `KeyInput`, `CharInput`) | written from memory of the 1.21.9+ change; most likely compile-error spot |
