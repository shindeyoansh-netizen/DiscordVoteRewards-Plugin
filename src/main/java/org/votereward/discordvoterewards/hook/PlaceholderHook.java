package org.votereward.discordvoterewards.hook;

import me.clip.placeholderapi.expansion.PlaceholderExpansion;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.votereward.discordvoterewards.database.DatabaseService;
import org.votereward.discordvoterewards.util.TimeFormat;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

public final class PlaceholderHook extends PlaceholderExpansion {
    private final JavaPlugin plugin;
    private final DatabaseService database;

    public PlaceholderHook(JavaPlugin plugin, DatabaseService database) {
        this.plugin = plugin;
        this.database = database;
    }

    @Override
    public @NotNull String getIdentifier() {
        return "dv";
    }

    @Override
    public @NotNull String getAuthor() {
        return "VoteReward";
    }

    @Override
    public @NotNull String getVersion() {
        return plugin.getPluginMeta().getVersion();
    }

    @Override
    public boolean persist() {
        return true;
    }

    @Override
    public String onRequest(OfflinePlayer player, @NotNull String params) {
        if (player == null) {
            return "";
        }
        if (params.equalsIgnoreCase("votes")) {
            return String.valueOf(database.votes(player.getUniqueId()).completeOnTimeout(0, 150, TimeUnit.MILLISECONDS).join());
        }
        if (params.equalsIgnoreCase("cooldown")) {
            Duration cooldown = Duration.ofHours(plugin.getConfig().getLong("cooldown-hours", 24));
            long remaining = database.cooldownRemaining(player, cooldown).completeOnTimeout(0L, 150, TimeUnit.MILLISECONDS).join();
            return remaining <= 0 ? "Ready" : TimeFormat.compact(remaining);
        }
        return null;
    }
}
