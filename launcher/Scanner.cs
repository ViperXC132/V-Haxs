using System.Diagnostics;
using System.IO;
using System.IO.Compression;
using System.Text.Json;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
namespace VHaxs.Launcher;

public sealed record ModInfo(string File, string Id, string Version);
public sealed record InstanceInfo(string Dir, bool HasVulkanMod)
{
    public override string ToString() => $"{Path.GetFileName(Dir)}{(HasVulkanMod ? "   [VulkanMod]" : "")}   -   {Dir}";
}

public static class Json
{
    public static JsonNode? Parse(string text) =>
        JsonNode.Parse(text, null, new JsonDocumentOptions { AllowTrailingCommas = true, CommentHandling = JsonCommentHandling.Skip });
}

public static class Scanner
{
    static readonly string[] Skip = { "libraries", "assets", "versions", "runtime", "logs", "crash-reports", "saves", "resourcepacks", "config", "shaderpacks" };
    static string AppData => Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);

    public static List<InstanceInfo> FindInstances()
    {
        var roots = new[] { ".minecraft", @".minecraft\instances", @".minecraft\profiles", "PrismLauncher", @"PrismLauncher\instances",
            "ModrinthApp", @"ModrinthApp\profiles", @"com.modrinth.theseus\profiles", "OneClient", @"OneClient\instances", "PolyMC", "MultiMC" };
        var found = new Dictionary<string, InstanceInfo>(StringComparer.OrdinalIgnoreCase);
        foreach (var r in roots) Walk(Path.Combine(AppData, r), 0, found);
        return found.Values.OrderByDescending(i => i.HasVulkanMod).ThenBy(i => i.Dir).ToList();
    }
    static void Walk(string dir, int depth, Dictionary<string, InstanceInfo> found)
    {
        if (depth > 3 || !Directory.Exists(dir)) return;
        try
        {
            var mods = Path.Combine(dir, "mods");
            if (Directory.Exists(mods))
                found[dir] = new InstanceInfo(dir, ReadMods(dir).Any(m => m.Id == "vulkanmod"));
            foreach (var sub in Directory.EnumerateDirectories(dir))
                if (!Skip.Contains(Path.GetFileName(sub), StringComparer.OrdinalIgnoreCase)) Walk(sub, depth + 1, found);
        }
        catch (UnauthorizedAccessException) { }
        catch (IOException) { }
    }

    public static List<string> FindProfiles(string root)
    {
        var res = new List<string>(); var vdir = Path.Combine(root, "versions");
        if (!Directory.Exists(vdir)) return res;
        foreach (var d in Directory.EnumerateDirectories(vdir))
        {
            var id = Path.GetFileName(d); var js = Path.Combine(d, id + ".json");
            try { if (File.Exists(js) && File.ReadAllText(js).Contains("fabric-loader")) res.Add(id); } catch (IOException) { }
        }
        return res;
    }

    public static List<ModInfo> ReadMods(string instanceDir)
    {
        var list = new List<ModInfo>(); var mods = Path.Combine(instanceDir, "mods");
        if (!Directory.Exists(mods)) return list;
        foreach (var jar in Directory.EnumerateFiles(mods, "*.jar"))
        {
            string id = "?", ver = "?";
            try
            {
                using var z = ZipFile.OpenRead(jar); var e = z.GetEntry("fabric.mod.json");
                if (e != null) { using var r = new StreamReader(e.Open()); var n = Json.Parse(r.ReadToEnd()); id = n?["id"]?.GetValue<string>() ?? "?"; ver = n?["version"]?.GetValue<string>() ?? "?"; }
            }
            catch (Exception) { /* unreadable jar -> listed as unknown */ }
            list.Add(new ModInfo(Path.GetFileName(jar), id, ver));
        }
        return list;
    }

    public static string? ReadJarVersion(string jar)
    {
        try { using var z = ZipFile.OpenRead(jar); var e = z.GetEntry("fabric.mod.json"); if (e == null) return null;
            using var r = new StreamReader(e.Open()); return Json.Parse(r.ReadToEnd())?["version"]?.GetValue<string>(); }
        catch (Exception) { return null; }
    }

    public static string? FindJava(Settings s)
    {
        if (!string.IsNullOrWhiteSpace(s.JavaPath) && File.Exists(s.JavaPath)) return s.JavaPath;
        var jh = Environment.GetEnvironmentVariable("JAVA_HOME");
        if (jh != null && File.Exists(Path.Combine(jh, "bin", "java.exe"))) return Path.Combine(jh, "bin", "java.exe");
        var rt = Path.Combine(s.GameRoot, "runtime");
        if (Directory.Exists(rt))
            foreach (var f in Directory.EnumerateFiles(rt, "java.exe", SearchOption.AllDirectories).OrderByDescending(x => x)) return f;
        return null;
    }

    public static int? JavaMajor(string java)
    {
        try
        {
            var psi = new ProcessStartInfo(java, "-version") { RedirectStandardError = true, UseShellExecute = false, CreateNoWindow = true };
            using var p = Process.Start(psi)!; var txt = p.StandardError.ReadToEnd(); p.WaitForExit(5000);
            var m = Regex.Match(txt, "version \"(\\d+)(?:\\.(\\d+))?");
            if (!m.Success) return null; int a = int.Parse(m.Groups[1].Value);
            return a == 1 && m.Groups[2].Success ? int.Parse(m.Groups[2].Value) : a;
        }
        catch (Exception) { return null; }
    }
}
