using System.IO;
namespace VHaxs.Launcher;

public sealed record Finding(string Level, string Text);

/// <summary>Static checks only. Passing them does NOT prove the game runs; only a real launch does.</summary>
public static class Compat
{
    static readonly string[] RenderConflicts = { "sodium", "iris", "optifine", "embeddium", "oculus", "canvas" };
    public static List<Finding> Run(Settings s)
    {
        var f = new List<Finding>();
        void Ok(string t) => f.Add(new("OK", t)); void Warn(string t) => f.Add(new("WARN", t)); void Err(string t) => f.Add(new("ERROR", t));
        if (!Directory.Exists(s.InstanceDir)) { Err("Instance directory is not set or does not exist."); return f; }
        var mods = Scanner.ReadMods(s.InstanceDir);
        if (!Directory.Exists(Path.Combine(s.InstanceDir, "mods"))) Err("Instance has no mods folder."); else Ok($"mods folder found ({mods.Count} jars)");
        if (mods.Any(m => m.Id == "vulkanmod")) Ok("VulkanMod " + mods.First(m => m.Id == "vulkanmod").Version + " present"); else Warn("VulkanMod not found in this instance's mods folder.");
        foreach (var m in mods.Where(m => RenderConflicts.Contains(m.Id))) Err($"Rendering conflict: '{m.Id}' ({m.File}) is known to clash with VulkanMod.");
        if (mods.Any(m => m.Id == "fabric-api")) Ok("Fabric API present"); else Err("Fabric API missing in the instance; HAX requires it.");
        if (string.IsNullOrWhiteSpace(s.VersionId)) Err("No Fabric version profile selected.");
        else
        {
            try
            {
                var d = CommandBuilder.Describe(s.GameRoot, s.VersionId);
                if (d.McVersion == "1.21.11") Ok("Minecraft 1.21.11"); else Err($"Minecraft {d.McVersion} (HAX targets 1.21.11).");
                if (d.LoaderVersion != null) Ok("Fabric Loader " + d.LoaderVersion); else Err("Profile has no Fabric Loader library.");
            }
            catch (Exception e) { Err("Profile unreadable: " + e.Message); }
        }
        var java = Scanner.FindJava(s);
        if (java == null) Err("Java not found. Set the path in Settings.");
        else { var maj = Scanner.JavaMajor(java); if (maj is >= 21) Ok($"Java {maj} ({java})"); else Err($"Java {(maj?.ToString() ?? "unknown")} at {java}; 21+ required."); }
        var hax = s.ResolveHaxJar();
        if (File.Exists(hax)) Ok($"HAX jar {Scanner.ReadJarVersion(hax) ?? "?"} ({hax})"); else Err("HAX jar missing: " + hax);
        return f;
    }
}
