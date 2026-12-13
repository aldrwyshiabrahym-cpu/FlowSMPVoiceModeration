package me.ixcloves.flowvoice;

import de.maxhenkel.voicechat.api.BukkitVoicechatService;
import net.kyori.adventure.key.Key;
import net.kyori.adventure.sound.Sound;
import net.kyori.adventure.text.Component;
import net.kyori.adventure.text.event.HoverEvent;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.plugin.java.JavaPlugin;

import java.util.logging.Level;

public final class VoiceModeration extends JavaPlugin implements Listener {
    Store store;
    volatile Settings settings;
    final Webhook webhook = new Webhook(this);

    @Override
    public void onEnable() {
        try {
            store = new Store(this);
            settings = new Settings(this);
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "A yml file is broken, fix it and restart", e);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        BukkitVoicechatService service = getServer().getServicesManager().load(BukkitVoicechatService.class);
        if (service == null) {
            getLogger().severe("Simple Voice Chat was not found");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        service.registerPlugin(new VoiceHook(this));
        Commands commands = new Commands(this);
        for (String name : getDescription().getCommands().keySet()) {
            getCommand(name).setExecutor(commands);
            getCommand(name).setTabCompleter(commands);
        }
        getServer().getPluginManager().registerEvents(this, this);
        getLogger().info("Flow SMP Voice Moderation by ixcloves enabled");
    }

    @EventHandler
    public void onJoin(PlayerJoinEvent e) {
        Punishment mute = store.active(Punishment.Type.MUTE, e.getPlayer().getUniqueId(), e.getPlayer().getName());
        if (mute != null && settings.config.getBoolean("join-reminder")) e.getPlayer().sendMessage(settings.text("mute-notice", mute));
    }

    boolean reload() {
        try {
            settings = new Settings(this);
            return true;
        } catch (Exception e) {
            getLogger().log(Level.SEVERE, "Reload failed", e);
            return false;
        }
    }

    void announce(Component message, String type) {
        if (settings.config.getBoolean("broadcast." + type)) {
            Bukkit.broadcast(message);
        } else {
            Bukkit.broadcast(message, "flowvoice.notify");
            Bukkit.getConsoleSender().sendMessage(message);
        }
    }

    void announceMute(Punishment p) {
        announce(settings.text("announce-mute", p)
                .hoverEvent(HoverEvent.showText(settings.text("announce-hover", p))), "mute");
    }

    /** Main thread only. */
    void sound(Player player, String key) {
        String name = settings.config.getString("sounds." + key, "");
        if (name.isEmpty() || !Key.parseable(name)) return;
        player.playSound(Sound.sound(Key.key(name), Sound.Source.MASTER,
                (float) settings.config.getDouble("sounds.volume"),
                (float) settings.config.getDouble("sounds.pitch")));
    }

    void runCommands(String path, String player, String id) {
        for (String line : settings.config.getStringList(path)) {
            Bukkit.dispatchCommand(Bukkit.getConsoleSender(),
                    line.replace("{player}", player).replace("{id}", id));
        }
    }
}
