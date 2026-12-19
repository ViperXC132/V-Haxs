# V-HAXS

Standalone Minecraft **bootstrapper + HAX client** for Minecraft Java **1.21.11**, Fabric, Windows 10/11.
HAX is attached **only** when you launch through V-HAXS (via Fabric's `-Dfabric.addMods`). Normal launcher launches are untouched; no instance files are modified; no process injection.

## Status
First scaffold. **Not yet compiled or run by the author** - see `docs/STATUS.md`. Do not treat anything here as verified until CI is green and you have launched it.

## Layout
- `launcher/` .NET 8 WPF app (Dashboard, Console, Instance Manager, Settings, Process Monitor)
- `mod/` Fabric mod "HAX" (Right Shift ClickGUI, 24 modules, `DrawContext` rendering only)
- `scripts/resolve-versions.py` fetches current Loader / Yarn / Fabric API versions for 1.21.11 from Fabric's metadata
- `.github/workflows/build.yml` builds both and uploads `V-HAXS-win64`

## Build (CI)
Push to GitHub -> Actions -> download artifact `V-HAXS-win64` (contains `V-HAXS.exe` and `hax/vhaxs-hax.jar`).

## Build (local)
```
python scripts/resolve-versions.py
cd mod && gradle build            # needs JDK 21 + Gradle 8.14+
dotnet publish launcher -c Release -r win-x64 --self-contained false -p:PublishSingleFile=true -o out
copy mod\build\libs\vhaxs-hax-1.0.0.jar out\hax\vhaxs-hax.jar
```

## Install / use
1. Unzip the artifact anywhere. Keep `hax\vhaxs-hax.jar` next to `V-HAXS.exe`.
2. Open **Instance Manager** -> Detect instances (or Browse), pick the VulkanMod instance and a Fabric profile, **Select**, then **Check compatibility**.
3. Dashboard -> **Launch Minecraft**.

## Requirements / limits (honest list)
- The instance needs **Fabric API** in its `mods/` folder (HAX depends on it) and a **Mojang-format Fabric profile** under `<game root>/versions/` with libraries already downloaded (launch it once in its own launcher). Launchers that keep no `versions/*.json` (e.g. some Prism/Modrinth layouts) are not supported yet.
- Launch is **offline** (username from Settings): no Microsoft/Mojang auth yet, so online servers requiring auth will reject you.
- Compatibility checks are static. Only an actual launch proves VulkanMod + HAX work together.
- The Glow modules use vanilla's outline pass and are marked experimental under VulkanMod.

## HAX modules (24)
Modules marked * refuse to enable outside singleplayer.
Combat: KillAura*, TriggerBot* | Movement: Sprint, Flight*, Speed*, BunnyHop, HighJump*, Glide, AutoWalk, Sneak, AirJump* | Render: Fullbright, MobGlow, PlayerGlow, ItemGlow | Player: AutoRespawn, AutoEat, AutoTool, AntiAFK | World: Nuker*, AutoMine, ClearWeather | Utility: DeathCoords, Panic
Config: `config/vhaxs-hax.json` (enabled modules). Target was ~40 modules; 24 shipped to keep this first build compilable.
