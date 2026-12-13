package me.ixcloves.flowvoice;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import org.bukkit.configuration.file.FileConfiguration;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.time.Duration;
import java.time.Instant;

final class Webhook {
    private final VoiceModeration plugin;
    private final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    Webhook(VoiceModeration plugin) {
        this.plugin = plugin;
    }

    /** event is ban, mute, unban or unmute. actor is the staff member doing it now. */
    void send(String event, Punishment p, String actor) {
        FileConfiguration c = plugin.settings.webhook;
        String url = c.getString("url").trim();
        String path = "events." + event + ".";
        if (!c.getBoolean("enabled") || url.isEmpty() || !c.getBoolean(path + "enabled")) return;

        boolean lifted = event.startsWith("un");
        JsonArray fields = new JsonArray();
        field(fields, c.getString("labels.player"), escape(p.name), true);
        field(fields, c.getString("labels.staff"), escape(actor), true);
        if (lifted) {
            field(fields, c.getString("labels.originally"), escape(p.staff), true);
            field(fields, c.getString("labels.original-reason"), escape(p.reason), false);
        } else {
            String length = p.expires == -1 ? plugin.settings.word("words.permanent")
                    : Text.duration(p.expires - p.created);
            field(fields, c.getString("labels.duration"), length, true);
            field(fields, c.getString("labels.reason"), escape(p.reason), false);
            if (c.getBoolean("show-expiry")) field(fields, c.getString("labels.expires"), p.expires == -1 ? plugin.settings.word("words.never")
                    : "<t:" + p.expires / 1000 + ":F> (<t:" + p.expires / 1000 + ":R>)", false);
        }
        if (c.getBoolean("show-id")) field(fields, c.getString("labels.id"), "`#" + p.id + "`", false);

        JsonObject embed = new JsonObject();
        embed.addProperty("title", c.getString(path + "title"));
        embed.addProperty("color", color(c.getString(path + "color")));
        embed.add("fields", fields);
        embed.addProperty("timestamp", Instant.now().toString());
        JsonObject footer = new JsonObject();
        footer.addProperty("text", c.getString("footer"));
        embed.add("footer", footer);
        if (c.getBoolean("show-player-head")) {
            JsonObject head = new JsonObject();
            String who = p.uuid.version() == 3 ? p.name : p.uuid.toString();
            head.addProperty("url", "https://mc-heads.net/avatar/" + who + "/128");
            embed.add("thumbnail", head);
        }

        JsonObject body = new JsonObject();
        body.addProperty("username", c.getString("username"));
        if (!c.getString("avatar-url").isEmpty()) body.addProperty("avatar_url", c.getString("avatar-url"));
        JsonArray embeds = new JsonArray();
        embeds.add(embed);
        body.add("embeds", embeds);
        JsonObject mentions = new JsonObject();
        mentions.add("parse", new JsonArray()); // reasons can never ping anyone
        String role = c.getString("ping-role-id").trim();
        if (role.matches("\\d{5,25}")) {
            body.addProperty("content", "<@&" + role + ">");
            JsonArray roles = new JsonArray();
            roles.add(role);
            mentions.add("roles", roles);
        }
        body.add("allowed_mentions", mentions);

        try {
            HttpRequest request = HttpRequest.newBuilder(URI.create(url))
                    .timeout(Duration.ofSeconds(10))
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(body.toString()))
                    .build();
            http.sendAsync(request, HttpResponse.BodyHandlers.discarding()).whenComplete((response, error) -> {
                if (error != null) plugin.getLogger().warning("Webhook failed: " + error.getClass().getSimpleName());
                else if (response.statusCode() >= 300) plugin.getLogger().warning("Webhook failed: HTTP " + response.statusCode());
            });
        } catch (IllegalArgumentException e) {
            plugin.getLogger().warning("The webhook url in webhook.yml is not valid");
        }
    }

    private static void field(JsonArray fields, String name, String value, boolean inline) {
        JsonObject f = new JsonObject();
        f.addProperty("name", name);
        f.addProperty("value", value.length() > 1000 ? value.substring(0, 1000) + "..." : value);
        f.addProperty("inline", inline);
        fields.add(f);
    }

    private static String escape(String text) {
        return text.replaceAll("([\\\\*_~`|>\\[\\]])", "\\\\$1");
    }

    private static int color(String hex) {
        try {
            return Integer.parseInt(hex.replace("#", ""), 16);
        } catch (NumberFormatException e) {
            return 0x7FD4FF;
        }
    }
}
