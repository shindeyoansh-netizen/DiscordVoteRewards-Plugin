package org.votereward.discordvoterewards.reward;

import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.Sound;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.votereward.discordvoterewards.config.MessageService;
import org.votereward.discordvoterewards.hook.VaultHook;
import org.votereward.discordvoterewards.logging.PluginLogService;

import java.util.HashMap;

public final class RewardService {
    private final JavaPlugin plugin;
    private final RewardManager rewardManager;
    private final VaultHook vaultHook;
    private final MessageService messages;
    private final PluginLogService claimLogger;

    public RewardService(JavaPlugin plugin, RewardManager rewardManager, VaultHook vaultHook, MessageService messages, PluginLogService claimLogger) {
        this.plugin = plugin;
        this.rewardManager = rewardManager;
        this.vaultHook = vaultHook;
        this.messages = messages;
        this.claimLogger = claimLogger;
    }

    public void reward(Player player, String discordUserId) {
        for (Reward reward : rewardManager.rewards()) {
            switch (reward.type()) {
                case ITEM -> giveItem(player, reward);
                case MONEY -> {
                    if (vaultHook.available()) {
                        vaultHook.deposit(player, reward.money());
                    }
                }
                case COMMAND -> Bukkit.dispatchCommand(Bukkit.getConsoleSender(), reward.command().replace("%player%", player.getName()));
            }
        }

        player.sendMessage(messages.color("vote-chat"));
        if (plugin.getConfig().getBoolean("titles.enabled", true)) {
            player.sendTitle(
                MessageService.colorize(plugin.getConfig().getString("titles.title", "")),
                MessageService.colorize(plugin.getConfig().getString("titles.subtitle", "")),
                10,
                60,
                20
            );
        }
        if (plugin.getConfig().getBoolean("sounds.enabled", true)) {
            playSound(player);
        }
        if (plugin.getConfig().getBoolean("broadcast.enabled", true)) {
            String message = plugin.getConfig().getString("broadcast.message", "&a%player% voted and received rewards!");
            Bukkit.broadcastMessage(MessageService.colorize(message.replace("%player%", player.getName())));
        }
        claimLogger.info("discordUserId=" + discordUserId + " player=" + player.getName() + " uuid=" + player.getUniqueId());
    }

    private void giveItem(Player player, Reward reward) {
        if (reward.item() == null || reward.item().getType() == Material.AIR) {
            return;
        }
        ItemStack item = reward.item().clone();
        item.setAmount(Math.max(1, reward.amount()));
        HashMap<Integer, ItemStack> leftovers = player.getInventory().addItem(item);
        leftovers.values().forEach(leftover -> player.getWorld().dropItemNaturally(player.getLocation(), leftover));
    }

    private void playSound(Player player) {
        String configured = plugin.getConfig().getString("sounds.sound", "ENTITY_PLAYER_LEVELUP");
        try {
            Sound sound = Sound.valueOf(configured);
            player.playSound(player.getLocation(), sound, 1.0f, 1.0f);
        } catch (IllegalArgumentException exception) {
            plugin.getLogger().warning("Invalid sound in config.yml: " + configured);
        }
    }
}
