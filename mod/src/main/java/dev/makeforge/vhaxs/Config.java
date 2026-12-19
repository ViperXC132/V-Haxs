package dev.makeforge.vhaxs;
import com.google.gson.*;
import net.fabricmc.loader.api.FabricLoader;
import java.nio.file.*;
import java.util.*;

public final class Config {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();
    private static Path path() { return FabricLoader.getInstance().getConfigDir().resolve("vhaxs-hax.json"); }
    public static Set<String> load() {
        try { Path p = path(); if (!Files.exists(p)) return new HashSet<>();
            JsonObject o = JsonParser.parseString(Files.readString(p)).getAsJsonObject(); Set<String> s = new HashSet<>();
            for (JsonElement e : o.getAsJsonArray("enabled")) s.add(e.getAsString()); return s;
        } catch (Exception e) { HaxClient.LOG.warn("Could not read config, using defaults", e); return new HashSet<>(); }
    }
    public static void save(Collection<String> enabled) {
        try { JsonObject o = new JsonObject(); JsonArray a = new JsonArray(); enabled.forEach(a::add); o.add("enabled", a);
            Path p = path(), tmp = p.resolveSibling(p.getFileName() + ".tmp");
            Files.writeString(tmp, GSON.toJson(o)); Files.move(tmp, p, StandardCopyOption.REPLACE_EXISTING);
        } catch (Exception e) { HaxClient.LOG.error("Could not save config", e); }
    }
}
