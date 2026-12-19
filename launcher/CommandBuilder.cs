using System.IO;
using System.Security.Cryptography;
using System.Text;
using System.Text.Json.Nodes;
using System.Text.RegularExpressions;
namespace VHaxs.Launcher;

public sealed record ProfileInfo(string Id, string McVersion, string? LoaderVersion);

/// <summary>Builds the real java command line from a Mojang-format version profile (Fabric profile inheriting vanilla).</summary>
public static class CommandBuilder
{
    public static JsonObject LoadProfile(string root, string id)
    {
        var path = Path.Combine(root, "versions", id, id + ".json");
        if (!File.Exists(path)) throw new FileNotFoundException($"Version profile not found: {path}");
        var o = Json.Parse(File.ReadAllText(path))!.AsObject();
        var inh = o["inheritsFrom"]?.GetValue<string>();
        if (inh == null) { o["_jar"] = id; return o; }
        var parent = LoadProfile(root, inh);
        var res = Json.Parse(parent.ToJsonString())!.AsObject();
        var libs = new JsonArray();
        foreach (var l in (o["libraries"] as JsonArray) ?? new JsonArray()) libs.Add(Json.Parse(l!.ToJsonString()));
        foreach (var l in (parent["libraries"] as JsonArray) ?? new JsonArray()) libs.Add(Json.Parse(l!.ToJsonString()));
        res["libraries"] = libs;
        res["mainClass"] = o["mainClass"]?.GetValue<string>() ?? parent["mainClass"]?.GetValue<string>();
        res["id"] = id; res["_jar"] = parent["_jar"]?.GetValue<string>() ?? inh;
        foreach (var kind in new[] { "jvm", "game" })
        {
            var arr = new JsonArray();
            foreach (var src in new[] { parent, o })
                if (src["arguments"]?[kind] is JsonArray a) foreach (var e in a) arr.Add(Json.Parse(e!.ToJsonString()));
            res["arguments"] ??= new JsonObject(); res["arguments"]![kind] = arr;
        }
        return res;
    }

    public static ProfileInfo Describe(string root, string id)
    {
        var p = LoadProfile(root, id); string? loader = null;
        foreach (var l in (JsonArray)p["libraries"]!) { var n = l!["name"]?.GetValue<string>(); if (n != null && n.StartsWith("net.fabricmc:fabric-loader:")) { loader = n.Split(':')[2]; break; } }
        var mc = Json.Parse(File.ReadAllText(Path.Combine(root, "versions", id, id + ".json")))!["inheritsFrom"]?.GetValue<string>() ?? id;
        return new ProfileInfo(id, mc, loader);
    }

    static bool Allowed(JsonNode? rules)
    {
        if (rules is not JsonArray a) return true;
        bool allow = false;
        foreach (var r in a)
        {
            bool act = r!["action"]?.GetValue<string>() == "allow", match = true;
            if (r["features"] != null) match = false;
            if (r["os"] is JsonObject os)
            {
                var n = os["name"]?.GetValue<string>(); if (n != null && n != "windows") match = false;
                var ar = os["arch"]?.GetValue<string>(); if (ar is "x86" or "arm64") match = false;
                var ver = os["version"]?.GetValue<string>();
                if (ver != null && !Regex.IsMatch(Environment.OSVersion.Version.ToString(), ver)) match = false;
            }
            if (match) allow = act;
        }
        return allow;
    }

    static string LibPath(JsonNode lib)
    {
        var p = lib["downloads"]?["artifact"]?["path"]?.GetValue<string>(); if (p != null) return p;
        var parts = lib["name"]!.GetValue<string>().Split(':');
        var cls = parts.Length > 3 ? "-" + parts[3] : "";
        return $"{parts[0].Replace('.', '/')}/{parts[1]}/{parts[2]}/{parts[1]}-{parts[2]}{cls}.jar";
    }

    static string OfflineUuid(string name)
    {
        var b = MD5.HashData(Encoding.UTF8.GetBytes("OfflinePlayer:" + name));
        b[6] = (byte)((b[6] & 0x0f) | 0x30); b[8] = (byte)((b[8] & 0x3f) | 0x80);
        var h = Convert.ToHexString(b).ToLowerInvariant();
        return $"{h[..8]}-{h[8..12]}-{h[12..16]}-{h[16..20]}-{h[20..]}";
    }

    public static List<string> Build(Settings s, string haxJar, out string mainClass)
    {
        var prof = LoadProfile(s.GameRoot, s.VersionId);
        mainClass = prof["mainClass"]!.GetValue<string>();
        var libDir = Path.Combine(s.GameRoot, "libraries"); var seen = new HashSet<string>(); var cp = new List<string>();
        foreach (var l in (JsonArray)prof["libraries"]!)
        {
            if (!Allowed(l!["rules"])) continue;
            var name = l["name"]!.GetValue<string>();
            if (name.EndsWith("natives-windows-x86") || name.EndsWith("natives-windows-arm64")) continue;
            var parts = name.Split(':'); var key = parts[0] + ":" + parts[1] + (parts.Length > 3 ? ":" + parts[3] : "");
            if (!seen.Add(key)) continue;
            var full = Path.Combine(libDir, LibPath(l).Replace('/', '\\'));
            if (!File.Exists(full)) throw new FileNotFoundException($"Missing library (launch the profile once with its original launcher so it downloads): {full}");
            cp.Add(full);
        }
        var jarId = prof["_jar"]!.GetValue<string>();
        var clientJar = Path.Combine(s.GameRoot, "versions", jarId, jarId + ".jar");
        if (!File.Exists(clientJar)) throw new FileNotFoundException($"Missing client jar: {clientJar}");
        cp.Add(clientJar);
        var natives = Path.Combine(s.GameRoot, "versions", s.VersionId, "natives"); Directory.CreateDirectory(natives);

        var vars = new Dictionary<string, string> {
            ["natives_directory"] = natives, ["launcher_name"] = "V-HAXS", ["launcher_version"] = "1.0.0",
            ["classpath"] = string.Join(';', cp), ["library_directory"] = libDir, ["classpath_separator"] = ";",
            ["auth_player_name"] = s.Username, ["version_name"] = s.VersionId, ["game_directory"] = s.InstanceDir,
            ["assets_root"] = Path.Combine(s.GameRoot, "assets"), ["assets_index_name"] = prof["assetIndex"]?["id"]?.GetValue<string>() ?? prof["assets"]?.GetValue<string>() ?? "",
            ["auth_uuid"] = OfflineUuid(s.Username), ["auth_access_token"] = "0", ["clientid"] = "", ["auth_xuid"] = "0",
            ["user_type"] = "legacy", ["version_type"] = "release" };
        string Sub(string t) { foreach (var kv in vars) t = t.Replace("${" + kv.Key + "}", kv.Value); return t; }
        List<string> Expand(JsonNode? arr)
        {
            var res = new List<string>(); if (arr is not JsonArray a) return res;
            foreach (var e in a)
            {
                if (e is JsonValue v) res.Add(Sub(v.GetValue<string>()));
                else if (e is JsonObject o && Allowed(o["rules"]))
                { if (o["value"] is JsonArray va) foreach (var x in va) res.Add(Sub(x!.GetValue<string>())); else if (o["value"] != null) res.Add(Sub(o["value"]!.GetValue<string>())); }
            }
            return res;
        }
        var jvm = Expand(prof["arguments"]?["jvm"]); var game = Expand(prof["arguments"]?["game"]);
        if (jvm.Count == 0 && game.Count == 0) throw new InvalidOperationException("Profile has no 'arguments' (legacy pre-1.13 profile is unsupported).");

        var args = new List<string> { $"-Xmx{s.RamMb}M", $"-Xms{Math.Min(s.RamMb, 1024)}M" };
        args.AddRange(jvm);
        args.Add("-Dfabric.addMods=" + haxJar);                 // HAX is loaded only for launches made by V-HAXS
        args.AddRange(s.ExtraArgs.Split(' ', StringSplitOptions.RemoveEmptyEntries));
        args.Add(mainClass); args.AddRange(game);
        return args;
    }
}
