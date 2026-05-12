package org.votereward.discordvoterewards;

import org.bukkit.Bukkit;
import org.bukkit.plugin.java.JavaPlugin;
import org.votereward.discordvoterewards.command.VoteBotCommand;
import org.votereward.discordvoterewards.config.MessageService;
import org.votereward.discordvoterewards.database.DatabaseService;
import org.votereward.discordvoterewards.discord.DiscordBotService;
import org.votereward.discordvoterewards.hook.PlaceholderHook;
import org.votereward.discordvoterewards.hook.VaultHook;
import org.votereward.discordvoterewards.logging.PluginLogService;
import org.votereward.discordvoterewards.reward.RewardManager;
import org.votereward.discordvoterewards.reward.RewardService;

import java.io.File;
import java.util.Objects;

public final class DiscordVoteRewardsPlugin extends JavaPlugin {
    private MessageService messages;
    private PluginLogService claimLogger;
    private DatabaseService databaseService;
    private RewardManager rewardManager;
    private RewardService rewardService;
    private DiscordBotService discordBotService;
    private VaultHook vaultHook;
    private PlaceholderHook placeholderHook;

    @Override
    public void onEnable() {
        createDefaultFiles();
        reloadConfig();

        messages = new MessageService(this);
        claimLogger = new PluginLogService(this);
        databaseService = new DatabaseService(this);
        databaseService.start();

        vaultHook = new VaultHook(this);
        rewardManager = new RewardManager(this);
        rewardService = new RewardService(this, rewardManager, vaultHook, messages, claimLogger);

        VoteBotCommand command = new VoteBotCommand(this, rewardManager, messages, vaultHook);
        Objects.requireNonNull(getCommand("votebot"), "votebot command missing from plugin.yml").setExecutor(command);
        Objects.requireNonNull(getCommand("votebot")).setTabCompleter(command);

        if (Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
            placeholderHook = new PlaceholderHook(this, databaseService);
            placeholderHook.register();
        }

        discordBotService = new DiscordBotService(this, databaseService, rewardService, messages);
        discordBotService.start();
    }

    @Override
    public void onDisable() {
        if (placeholderHook != null) {
            placeholderHook.unregister();
        }
        if (discordBotService != null) {
            discordBotService.shutdown();
        }
        if (databaseService != null) {
            databaseService.shutdown();
        }
        if (claimLogger != null) {
            claimLogger.close();
        }
    }

    public void reloadPlugin() {
        reloadConfig();
        messages.reload();
        rewardManager.reload();
        if (discordBotService != null) {
            discordBotService.restart();
        }
    }

    private void createDefaultFiles() {
        if (!getDataFolder().exists() && !getDataFolder().mkdirs()) {
            getLogger().warning("Could not create plugin data folder.");
        }
        saveDefaultConfig();
        saveResourceIfMissing("messages.yml");
        saveResourceIfMissing("rewards.yml");
        File logs = new File(getDataFolder(), "logs");
        if (!logs.exists() && !logs.mkdirs()) {
            getLogger().warning("Could not create logs folder.");
        }
        File database = new File(getDataFolder(), "database.db");
        try {
            if (!database.exists() && !database.createNewFile()) {
                getLogger().warning("Could not create database.db.");
            }
        } catch (Exception exception) {
            getLogger().warning("Could not create database.db: " + exception.getMessage());
        }
    }

    private void saveResourceIfMissing(String name) {
        File target = new File(getDataFolder(), name);
        if (!target.exists()) {
            saveResource(name, false);
        }
    }

    public DatabaseService database() {
        return databaseService;
    }
}
