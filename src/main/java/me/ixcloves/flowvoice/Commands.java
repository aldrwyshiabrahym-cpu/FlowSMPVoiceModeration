package me.ixcloves.flowvoice;

import net.kyori.adventure.title.Title;
import org.bukkit.Bukkit;
import org.bukkit.OfflinePlayer;
import org.bukkit.command.Command;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabExecutor;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;

import java.util.*;
import java.util.function.BiConsumer;

final class Commands implements TabExecutor {
    private final VoiceModeration plugin;

    Commands(VoiceModeration plugin) {
        this.plugin = plugin;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        switch (command.getName()) {
            case "mutevoice" -> {
                if (args.length < 2) return false;
                ConfigurationSection preset = plugin.settings.offenses
                        .getConfigurationSection("offenses." + args[1].toLowerCase(Locale.ROOT));
                if (preset == null) {
                    tell(sender, "unknown-reason");
                    return true;
                }
                long time = Text.parse(preset.getString("duration", ""));
                if (time == 0) {
                    tell(sender, "bad-reason");
                    return true;
                }
                String reason = preset.getString("reason", args[1]);
                find(sender, args[0], (id, name) -> mute(sender, id, name, reason, time));
            }
            case "tempvoicemute" -> {
                if (args.length < 2) return false;
                long time = Text.parse(args[1]);
                if (time == 0) {
                    tell(sender, "invalid-duration");
                    return true;
                }
                String reason = args.length == 2 ? plugin.settings.config.getString("default-reason")
                        : String.join(" ", Arrays.copyOfRange(args, 2, args.length));
                find(sender, args[0], (id, name) -> mute(sender, id, name, reason, time));
            }
            case "voiceunmute" -> {
                if (args.length < 1) return false;
                find(sender, args[0], (id, name) -> unmute(sender, id, name));
            }
            case "flowvoice" -> {
                if (args.length < 1) return false;
                if (args[0].equalsIgnoreCase("reload")) {
                    tell(sender, plugin.reload() ? "reloaded" : "reload-failed");
                } else if (args[0].equalsIgnoreCase("reasons")) {
                    sender.sendMessage(String.join(", ", reasons()));
                } else {
                    return false;
                }
            }
            default -> {
                return false;
            }
        }
        return true;
    }

    private void tell(CommandSender to, String key, String... values) {
        to.sendMessage(plugin.settings.text(key, values));
    }

    private void find(CommandSender sender, String input, BiConsumer<UUID, String> action) {
        if (!input.matches("\\.?[A-Za-z0-9_]{1,16}")) {
            tell(sender, "invalid-name");
            return;
        }
        Player online = Bukkit.getPlayerExact(input);
        if (online != null) {
            action.accept(online.getUniqueId(), online.getName());
            return;
        }
        for (int i = plugin.store.all.size() - 1; i >= 0; i--) {
            Punishment p = plugin.store.all.get(i);
            if (p.name.equalsIgnoreCase(input)) {
                action.accept(p.uuid, p.name);
                return;
            }
        }
        OfflinePlayer cached = Bukkit.getOfflinePlayerIfCached(input);
        if (cached != null) {
            action.accept(cached.getUniqueId(), input);
            return;
        }
        if (!Bukkit.getOnlineMode()) {
            action.accept(Bukkit.getOfflinePlayer(input).getUniqueId(), input);
            return;
        }
        Bukkit.getScheduler().runTaskAsynchronously(plugin, () -> {
            var profile = Bukkit.createProfile(input);
            boolean found = profile.complete(false) && profile.getId() != null;
            Bukkit.getScheduler().runTask(plugin, () -> {
                if (found) action.accept(profile.getId(), profile.getName());
                else tell(sender, "not-found", "player", input);
            });
        });
    }

    private void mute(CommandSender sender, UUID uuid, String name, String reason, long time) {
        Player target = Bukkit.getPlayer(uuid);
        if (sender instanceof Player staff) {
            if (staff.getUniqueId().equals(uuid) && !plugin.settings.config.getBoolean("allow-self-mute")) {
                tell(sender, "self");
                return;
            }
            if (target != null && target.hasPermission("flowvoice.exempt")) {
                tell(sender, "exempt");
                return;
            }
        }
        if (plugin.store.active(Punishment.Type.MUTE, uuid, name) != null) {
            tell(sender, "already-muted", "player", name);
            return;
        }
        long now = System.currentTimeMillis();
        String id = UUID.randomUUID().toString().substring(0, 8).toUpperCase(Locale.ROOT);
        Punishment p = new Punishment(id, Punishment.Type.MUTE, uuid, name, reason, sender.getName(),
                now, time == -1 ? -1 : now + time);
        plugin.store.all.add(p);
        plugin.store.save();
        if (target != null) {
            target.sendMessage(plugin.settings.text("mute-notice", p));
            if (plugin.settings.config.getBoolean("title-on-mute")) {
                target.showTitle(Title.title(plugin.settings.text("title", p), plugin.settings.text("subtitle", p)));
            }
            plugin.sound(target, "muted");
        }
        plugin.runCommands("commands-on-mute", name, id);
        plugin.announceMute(p);
        plugin.webhook.send("mute", p, sender.getName());
        tell(sender, "done", "id", id);
    }

    private void unmute(CommandSender sender, UUID uuid, String name) {
        Punishment p = plugin.store.active(Punishment.Type.MUTE, uuid, name);
        if (p == null) {
            tell(sender, "not-muted", "player", name);
            return;
        }
        p.removedBy = sender.getName();
        p.removedAt = System.currentTimeMillis();
        plugin.store.save();
        plugin.webhook.send("unmute", p, sender.getName());
        plugin.announce(plugin.settings.text("announce-unmute", "player", name, "staff", sender.getName()), "unmute");
        Player target = Bukkit.getPlayer(uuid);
        if (target != null) {
            tell(target, "can-talk");
            plugin.sound(target, "unmuted");
        }
        plugin.runCommands("commands-on-unmute", name, p.id);
    }

    private Set<String> reasons() {
        ConfigurationSection s = plugin.settings.offenses.getConfigurationSection("offenses");
        return s == null ? Set.of() : s.getKeys(false);
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String label, String[] args) {
        if (args.length == 1) {
            if (!command.getName().equals("flowvoice")) return null; // online player names
            return List.of("reload", "reasons");
        }
        Collection<String> options = List.of();
        if (args.length == 2) {
            options = switch (command.getName()) {
                case "mutevoice" -> reasons();
                case "tempvoicemute" -> plugin.settings.config.getStringList("duration-suggestions");
                default -> List.of();
            };
        }
        String typed = args[args.length - 1].toLowerCase(Locale.ROOT);
        return options.stream().filter(o -> o.startsWith(typed)).toList();
    }
}
