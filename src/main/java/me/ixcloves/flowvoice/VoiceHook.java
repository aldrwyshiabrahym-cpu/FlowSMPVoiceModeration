package me.ixcloves.flowvoice;

import de.maxhenkel.voicechat.api.VoicechatConnection;
import de.maxhenkel.voicechat.api.VoicechatPlugin;
import de.maxhenkel.voicechat.api.events.EventRegistration;
import de.maxhenkel.voicechat.api.events.MicrophonePacketEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;

import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

final class VoiceHook implements VoicechatPlugin {
    private final VoiceModeration plugin;
    private final Map<UUID, Long> lastShown = new ConcurrentHashMap<>();

    private final Map<UUID, Long> lastChat = new ConcurrentHashMap<>();

    VoiceHook(VoiceModeration plugin) {
        this.plugin = plugin;
    }

    @Override
    public String getPluginId() {
        return "flowsmp_voice_moderation";
    }

    @Override
    public void registerEvents(EventRegistration registration) {
        registration.registerEvent(MicrophonePacketEvent.class, this::onMicrophone);
    }

    private void onMicrophone(MicrophonePacketEvent event) {
        VoicechatConnection connection = event.getSenderConnection();
        if (connection == null || !(connection.getPlayer().getPlayer() instanceof Player player)) return;

        Punishment mute = plugin.store.active(Punishment.Type.MUTE, player.getUniqueId(), player.getName());
        if (mute == null) return;
        event.cancel(); // nobody hears them, in proximity or in groups

        if (due(lastShown, player.getUniqueId(), "actionbar-interval-ms")) {
            if (plugin.settings.config.getBoolean("actionbar-enabled")) {
                player.sendActionBar(plugin.settings.text("actionbar", mute));
            }
        }
        if (due(lastChat, player.getUniqueId(), "reminder-interval-ms")) {
            if (plugin.settings.config.getBoolean("chat-reminder-while-talking")) {
                player.sendMessage(plugin.settings.text("mute-notice", mute));
            }
            Bukkit.getScheduler().runTask(plugin, () -> plugin.sound(player, "blocked"));
        }
    }

    private boolean due(Map<UUID, Long> last, UUID id, String intervalKey) {
        long now = System.currentTimeMillis();
        Long before = last.get(id);
        if (before != null && now - before < plugin.settings.config.getLong(intervalKey)) return false;
        last.put(id, now);
        return true;
    }
}
