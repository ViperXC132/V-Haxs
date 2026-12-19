using System.IO;
using System.Text.Json;
namespace VHaxs.Launcher;

public sealed class Settings
{
    public string JavaPath { get; set; } = "";
    public int RamMb { get; set; } = 4096;
    public string GameRoot { get; set; } = "";     // folder containing versions/, libraries/, assets/
    public string InstanceDir { get; set; } = "";  // game directory (contains mods/)
    public string VersionId { get; set; } = "";    // Fabric profile id under GameRoot/versions
    public string ExtraArgs { get; set; } = "";
    public string Username { get; set; } = "Player";
    public string HaxJar { get; set; } = "";

    static string AppData => Environment.GetFolderPath(Environment.SpecialFolder.ApplicationData);
    public static string Dir => Path.Combine(AppData, "V-Haxs");
    public static string FilePath => Path.Combine(Dir, "settings.json");

    public static Settings Load()
    {
        try { if (File.Exists(FilePath)) return JsonSerializer.Deserialize<Settings>(File.ReadAllText(FilePath)) ?? new(); }
        catch (Exception) { /* corrupt file -> defaults */ }
        return new Settings { GameRoot = Path.Combine(AppData, ".minecraft") };
    }
    public void Save()
    {
        Directory.CreateDirectory(Dir);
        var tmp = FilePath + ".tmp";
        File.WriteAllText(tmp, JsonSerializer.Serialize(this, new JsonSerializerOptions { WriteIndented = true }));
        File.Move(tmp, FilePath, true);
    }
    public string ResolveHaxJar()
    {
        if (!string.IsNullOrWhiteSpace(HaxJar) && File.Exists(HaxJar)) return HaxJar;
        return Path.Combine(AppContext.BaseDirectory, "hax", "vhaxs-hax.jar");
    }
}
