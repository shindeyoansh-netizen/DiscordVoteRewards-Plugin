package org.votereward.discordvoterewards.logging;

import org.bukkit.plugin.java.JavaPlugin;

import java.io.BufferedWriter;
import java.io.File;
import java.io.FileWriter;
import java.io.IOException;
import java.time.Instant;

public final class PluginLogService implements AutoCloseable {
    private final JavaPlugin plugin;
    private final BufferedWriter writer;

    public PluginLogService(JavaPlugin plugin) {
        this.plugin = plugin;
        try {
            File logs = new File(plugin.getDataFolder(), "logs");
            if (!logs.exists()) {
                logs.mkdirs();
            }
            writer = new BufferedWriter(new FileWriter(new File(logs, "claims.log"), true));
        } catch (IOException exception) {
            throw new IllegalStateException("Could not open claims log", exception);
        }
    }

    public synchronized void info(String message) {
        try {
            writer.write("[" + Instant.now() + "] " + message);
            writer.newLine();
            writer.flush();
        } catch (IOException exception) {
            plugin.getLogger().warning("Could not write claim log: " + exception.getMessage());
        }
    }

    @Override
    public synchronized void close() {
        try {
            writer.close();
        } catch (IOException ignored) {
        }
    }
}
