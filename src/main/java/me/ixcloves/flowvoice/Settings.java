package me.ixcloves.flowvoice;

import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.ClickEvent;
import net.kyori.adventure.text.format.TextColor;
import net.kyori.adventure.text.minimessage.MiniMessage;
import net.kyori.adventure.text.minimessage.tag.resolver.Placeholder;
import net.kyori.adventure.text.minimessage.tag.resolver.TagResolver;
import org.bukkit.configuration.InvalidConfigurationException;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;

import java.io.File;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Locale;

/** Immutable snapshot of all config files, swapped on reload. */
final class Settings {
    final FileConfiguration config, messages, offenses, webhook;
    private final DateTimeFormatter dates;

    Settings(VoiceModeration plugin) throws IOException, InvalidConfigurationException {
        config = load(plugin, "config.yml", true);
        messages = load(plugin, "messages.yml", true);
        offenses = load(plugin, "offenses.yml", false); // no defaults, so removed reasons stay removed
        webhook = load(plugin, "webhook.yml", true);
        dates = DateTimeFormatter.ofPattern(config.getString("date-format"), Locale.ENGLISH)
                .withZone(ZoneId.of(config.getString("timezone")));
    }

    private static FileConfiguration load(VoiceModeration plugin, String name, boolean defaults)
            throws IOException, InvalidConfigurationException {
        File file = new File(plugin.getDataFolder(), name);
        if (!file.exists()) plugin.saveResource(name, false);
        YamlConfiguration yml = new YamlConfiguration();
        yml.load(file);
        if (defaults) {
            try (var in = new InputStreamReader(plugin.getResource(name), StandardCharsets.UTF_8)) {
                yml.setDefaults(YamlConfiguration.loadConfiguration(in));
            }
        }
        return yml;
    }

    private TextColor color(String key, int fallback) {
        TextColor c = TextColor.fromHexString(config.getString("colors." + key, ""));
        return c != null ? c : TextColor.color(fallback);
    }

    private String raw(String key) {
        if (messages.isList(key)) return String.join("\n", messages.getStringList(key));
        return messages.getString(key, key);
    }

    /** values are name, value pairs; they are inserted as plain text. */
    Component text(String key, String... values) {
        String link = config.getString("discord-link", "");
        TagResolver.Builder tags = TagResolver.builder()
                .resolver(Placeholder.styling("main", color("main", 0x7FD4FF)))
                .resolver(Placeholder.styling("deep", color("deep", 0x3AAFE8)))
                .resolver(Placeholder.styling("pale", color("pale", 0xD6F3FF)))
                .resolver(Placeholder.unparsed("server", config.getString("server-name", "")))
                .resolver(Placeholder.component("discord", Component.text(link).clickEvent(
                        ClickEvent.openUrl(link.startsWith("http") ? link : "https://" + link))));
        for (int i = 0; i + 1 < values.length; i += 2) {
            tags.resolver(Placeholder.unparsed(values[i], values[i + 1]));
        }
        if (!key.equals("prefix")) tags.resolver(Placeholder.component("prefix", text("prefix")));
        return MiniMessage.miniMessage().deserialize(raw(key), tags.build());
    }

    Component text(String key, Punishment p, String... extra) {
        String length = p.expires == -1 ? raw("words.permanent") : Text.duration(p.expires - p.created);
        String left = p.expires == -1 ? raw("words.never")
                : Text.duration(Math.max(0, p.expires - System.currentTimeMillis()));
        List<String> values = new java.util.ArrayList<>(List.of("player", p.name, "reason", p.reason,
                "staff", p.staff, "duration", length, "left", left,
                "date", dates.format(Instant.ofEpochMilli(p.created)), "id", p.id));
        values.addAll(List.of(extra));
        return text(key, values.toArray(String[]::new));
    }

    String word(String key) {
        return raw(key);
    }
}
