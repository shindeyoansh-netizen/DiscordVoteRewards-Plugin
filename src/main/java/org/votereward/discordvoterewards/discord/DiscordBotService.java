package org.votereward.discordvoterewards.discord;

import net.dv8tion.jda.api.EmbedBuilder;
import net.dv8tion.jda.api.JDA;
import net.dv8tion.jda.api.JDABuilder;
import net.dv8tion.jda.api.entities.Guild;
import net.dv8tion.jda.api.events.interaction.command.SlashCommandInteractionEvent;
import net.dv8tion.jda.api.hooks.ListenerAdapter;
import net.dv8tion.jda.api.interactions.commands.OptionType;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.votereward.discordvoterewards.config.MessageService;
import org.votereward.discordvoterewards.database.DatabaseService;
import org.votereward.discordvoterewards.reward.RewardService;
import org.votereward.discordvoterewards.util.TimeFormat;

import java.awt.Color;
import java.time.Duration;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class DiscordBotService extends ListenerAdapter {
    private final JavaPlugin plugin;
    private final DatabaseService database;
    private final RewardService rewardService;
    private final MessageService messages;
    private final ExecutorService discordExecutor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "DiscordVoteRewards-JDA");
        thread.setDaemon(true);
        return thread;
    });
    private JDA jda;

    public DiscordBotService(JavaPlugin plugin, DatabaseService database, RewardService rewardService, MessageService messages) {
        this.plugin = plugin;
        this.database = database;
        this.rewardService = rewardService;
        this.messages = messages;
    }

    public void start() {
        String token = plugin.getConfig().getString("discord.token", "");
        if (token == null || token.isBlank() || token.equals("PUT_BOT_TOKEN_HERE")) {
            plugin.getLogger().warning("Discord bot token is not configured. Set discord.token in config.yml.");
            return;
        }
        CompletableFuture.runAsync(() -> {
            try {
                jda = JDABuilder.createLight(token)
                    .addEventListeners(this)
                    .setAutoReconnect(true)
                    .build();
                jda.awaitReady();
                registerSlashCommand();
                plugin.getLogger().info("Discord bot connected.");
            } catch (Exception exception) {
                plugin.getLogger().severe("Could not start Discord bot: " + exception.getMessage());
            }
        }, discordExecutor);
    }

    public void restart() {
        shutdownJda();
        start();
    }

    public void shutdown() {
        shutdownJda();
        discordExecutor.shutdownNow();
    }

    private void shutdownJda() {
        if (jda != null) {
            jda.shutdownNow();
            jda = null;
        }
    }

    private void registerSlashCommand() {
        String guildId = plugin.getConfig().getString("discord.guild-id", "");
        if (guildId == null || guildId.isBlank() || guildId.equals("YOUR_GUILD_ID")) {
            plugin.getLogger().warning("Discord guild ID is not configured. Slash command registration skipped.");
            return;
        }
        Guild guild = jda.getGuildById(guildId);
        if (guild == null) {
            plugin.getLogger().warning("Configured Discord guild was not found: " + guildId);
            return;
        }
        guild.upsertCommand("vote", "Claim Minecraft vote rewards.")
            .addOption(OptionType.STRING, "ign", "Your Minecraft name", true)
            .queue();
    }

    @Override
    public void onSlashCommandInteraction(@NotNull SlashCommandInteractionEvent event) {
        if (!event.getName().equals("vote")) {
            return;
        }
        String playerName = event.getOption("ign") == null ? "" : event.getOption("ign").getAsString();
        event.deferReply(true).queue();

        handleClaim(event, playerName);
    }

    private void handleClaim(SlashCommandInteractionEvent event, String playerName) {
        Bukkit.getScheduler().runTask(plugin, () -> {
            Player player = Bukkit.getPlayerExact(playerName);
            if (player == null && !playerName.isBlank()) {
                player = Bukkit.getOnlinePlayers().stream()
                    .filter(online -> online.getName().equalsIgnoreCase(playerName))
                    .findFirst()
                    .orElse(null);
            }
            if (playerName.isBlank() || !playerName.matches("^[A-Za-z0-9_]{3,16}$")) {
                event.getHook().editOriginalEmbeds(embed("discord.invalid-player").build()).queue();
                return;
            }
            if (player == null) {
                EmbedBuilder embed = embed("discord.offline")
                    .setDescription(messages.raw("discord.offline.description").replace("%player%", playerName));
                event.getHook().editOriginalEmbeds(embed.build()).queue();
                return;
            }

            Player target = player;
            Duration cooldown = Duration.ofHours(plugin.getConfig().getLong("cooldown-hours", 24));
            database.attemptClaim(event.getUser().getId(), target.getUniqueId(), target.getName(), cooldown)
                .thenAccept(state -> Bukkit.getScheduler().runTask(plugin, () -> {
                    if (state.onCooldown()) {
                        EmbedBuilder embed = embed("discord.cooldown")
                            .setDescription(messages.raw("discord.cooldown.description").replace("%cooldown%", TimeFormat.compact(state.remainingMillis())));
                        event.getHook().editOriginalEmbeds(embed.build()).queue();
                        return;
                    }
                    rewardService.reward(target, event.getUser().getId());
                    EmbedBuilder embed = embed("discord.success")
                        .setDescription(messages.raw("discord.success.description").replace("%player%", target.getName()));
                    event.getHook().editOriginalEmbeds(embed.build()).queue();
                }))
                .exceptionally(throwable -> {
                    plugin.getLogger().severe("Discord vote claim failed: " + throwable.getMessage());
                    event.getHook().editOriginalEmbeds(embed("discord.error").build()).queue();
                    return null;
                });
        });
    }

    private EmbedBuilder embed(String path) {
        return new EmbedBuilder()
            .setTitle(messages.raw(path + ".title"))
            .setDescription(messages.raw(path + ".description"))
            .setColor(parseColor(messages.raw(path + ".color")));
    }

    private Color parseColor(String value) {
        try {
            return Color.decode(value);
        } catch (NumberFormatException exception) {
            return Color.GRAY;
        }
    }
}
