package me.ixcloves.flowvoice;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Level;

final class Store {
    private final VoiceModeration plugin;
    private final File file;
    final List<Punishment> all = new CopyOnWriteArrayList<>();

    Store(VoiceModeration plugin) throws IOException, InvalidConfigurationException {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "data.yml");
        if (!file.exists()) return;
        YamlConfiguration yml = new YamlConfiguration();
        yml.load(file); // throws on a broken file so it never gets overwritten
        ConfigurationSection root = yml.getConfigurationSection("punishments");
        if (root == null) return;
        for (String id : root.getKeys(false)) {
            ConfigurationSection s = root.getConfigurationSection(id);
            Punishment p = new Punishment(id, Punishment.Type.valueOf(s.getString("type")),
                    UUID.fromString(s.getString("uuid")), s.getString("name"), s.getString("reason"),
                    s.getString("staff"), s.getLong("created"), s.getLong("expires"));
            p.removedBy = s.getString("removedBy");
            p.removedAt = s.getLong("removedAt");
            all.add(p);
        }
    }

    void save() {
        YamlConfiguration yml = new YamlConfiguration();
        for (Punishment p : all) {
            ConfigurationSection s = yml.createSection("punishments." + p.id);
            s.set("type", p.type.name());
            s.set("uuid", p.uuid.toString());
            s.set("name", p.name);
            s.set("reason", p.reason);
            s.set("staff", p.staff);
            s.set("created", p.created);
            s.set("expires", p.expires);
            s.set("removedBy", p.removedBy);
            s.set("removedAt", p.removedAt);
        }
        try {
            yml.save(file);
        } catch (IOException e) {
            plugin.getLogger().log(Level.SEVERE, "Could not save data.yml", e);
        }
    }

    Punishment active(Punishment.Type type, UUID uuid, String name) {
        for (Punishment p : all) {
            if (p.type != type || !p.active()) continue;
            // version 3 = offline-mode UUID, so also match those by name
            if (p.uuid.equals(uuid) || (p.uuid.version() == 3 && p.name.equalsIgnoreCase(name))) return p;
        }
        return null;
    }
}
