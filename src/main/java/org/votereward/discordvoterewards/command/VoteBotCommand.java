package org.votereward.discordvoterewards.command;

import org.bukkit.Material;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.command.TabCompleter;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;
import org.votereward.discordvoterewards.DiscordVoteRewardsPlugin;
import org.votereward.discordvoterewards.config.MessageService;
import org.votereward.discordvoterewards.hook.VaultHook;
import org.votereward.discordvoterewards.reward.Reward;
import org.votereward.discordvoterewards.reward.RewardManager;

import java.util.ArrayList;
import java.util.List;

public final class VoteBotCommand implements CommandExecutor, TabCompleter {
    private final DiscordVoteRewardsPlugin plugin;
    private final RewardManager rewardManager;
    private final MessageService messages;
    private final VaultHook vaultHook;

    public VoteBotCommand(DiscordVoteRewardsPlugin plugin, RewardManager rewardManager, MessageService messages, VaultHook vaultHook) {
        this.plugin = plugin;
        this.rewardManager = rewardManager;
        this.messages = messages;
        this.vaultHook = vaultHook;
    }

    @Override
    public boolean onCommand(CommandSender sender, Command command, String label, String[] args) {
        if (!sender.hasPermission("discordvoterewards.admin")) {
            sender.sendMessage(messages.prefixed("no-permission"));
            return true;
        }
        if (args.length == 0) {
            sendHelp(sender);
            return true;
        }
        switch (args[0].toLowerCase()) {
            case "additem" -> addItem(sender, args);
            case "reward" -> addReward(sender, args);
            case "rewards" -> listRewards(sender);
            case "removereward" -> removeReward(sender, args);
            case "reload" -> {
                plugin.reloadPlugin();
                sender.sendMessage(messages.prefixed("reload"));
            }
            default -> sendHelp(sender);
        }
        return true;
    }

    private void addItem(CommandSender sender, String[] args) {
        if (!(sender instanceof Player player)) {
            sender.sendMessage(messages.prefixed("player-only"));
            return;
        }
        if (args.length < 2) {
            sendHelp(sender);
            return;
        }
        Integer amount = parseInt(sender, args[1]);
        if (amount == null) {
            return;
        }
        ItemStack hand = player.getInventory().getItemInMainHand();
        if (hand.getType() == Material.AIR) {
            sender.sendMessage(messages.prefixed("empty-hand"));
            return;
        }
        Reward reward = rewardManager.addItem(hand, amount);
        sender.sendMessage(messages.replace(messages.raw("prefix") + messages.raw("item-added"), "%id%", String.valueOf(reward.id()), "%amount%", String.valueOf(amount)));
    }

    private void addReward(CommandSender sender, String[] args) {
        if (args.length < 3) {
            sendHelp(sender);
            return;
        }
        if (args[1].equalsIgnoreCase("money")) {
            Double amount = parseDouble(sender, args[2]);
            if (amount == null) {
                return;
            }
            if (!vaultHook.available()) {
                sender.sendMessage(MessageService.colorize("&eVault economy is not available. The reward was saved but will be skipped until Vault is installed."));
            }
            Reward reward = rewardManager.addMoney(amount);
            sender.sendMessage(messages.replace(messages.raw("prefix") + messages.raw("money-added"), "%id%", String.valueOf(reward.id()), "%amount%", String.valueOf(amount)));
            return;
        }
        if (args[1].equalsIgnoreCase("command")) {
            String command = String.join(" ", List.of(args).subList(2, args.length));
            Reward reward = rewardManager.addCommand(command);
            sender.sendMessage(messages.replace(messages.raw("prefix") + messages.raw("command-added"), "%id%", String.valueOf(reward.id())));
            return;
        }
        sendHelp(sender);
    }

    private void listRewards(CommandSender sender) {
        List<Reward> rewards = rewardManager.rewards();
        if (rewards.isEmpty()) {
            sender.sendMessage(messages.prefixed("rewards-empty"));
            return;
        }
        sender.sendMessage(messages.color("rewards-header"));
        for (Reward reward : rewards) {
            sender.sendMessage(messages.replace(messages.raw("reward-line"), "%id%", String.valueOf(reward.id()), "%description%", reward.description()));
        }
    }

    private void removeReward(CommandSender sender, String[] args) {
        if (args.length < 2) {
            sendHelp(sender);
            return;
        }
        Integer id = parseInt(sender, args[1]);
        if (id == null) {
            return;
        }
        if (!rewardManager.remove(id)) {
            sender.sendMessage(messages.replace(messages.raw("prefix") + messages.raw("invalid-reward-id"), "%id%", String.valueOf(id)));
            return;
        }
        sender.sendMessage(messages.replace(messages.raw("prefix") + messages.raw("reward-removed"), "%id%", String.valueOf(id)));
    }

    private Integer parseInt(CommandSender sender, String input) {
        try {
            return Integer.parseInt(input);
        } catch (NumberFormatException exception) {
            sender.sendMessage(messages.prefixed("invalid-number"));
            return null;
        }
    }

    private Double parseDouble(CommandSender sender, String input) {
        try {
            return Double.parseDouble(input);
        } catch (NumberFormatException exception) {
            sender.sendMessage(messages.prefixed("invalid-number"));
            return null;
        }
    }

    private void sendHelp(CommandSender sender) {
        sender.sendMessage(MessageService.colorize("&6/votebot additem <amount>"));
        sender.sendMessage(MessageService.colorize("&6/votebot reward money <amount>"));
        sender.sendMessage(MessageService.colorize("&6/votebot reward command <command>"));
        sender.sendMessage(MessageService.colorize("&6/votebot rewards"));
        sender.sendMessage(MessageService.colorize("&6/votebot removereward <id>"));
        sender.sendMessage(MessageService.colorize("&6/votebot reload"));
    }

    @Override
    public List<String> onTabComplete(CommandSender sender, Command command, String alias, String[] args) {
        if (!sender.hasPermission("discordvoterewards.admin")) {
            return List.of();
        }
        if (args.length == 1) {
            return partial(args[0], List.of("additem", "reward", "rewards", "removereward", "reload"));
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("reward")) {
            return partial(args[1], List.of("money", "command"));
        }
        if (args.length == 2 && args[0].equalsIgnoreCase("removereward")) {
            return rewardManager.rewards().stream().map(reward -> String.valueOf(reward.id())).toList();
        }
        return List.of();
    }

    private List<String> partial(String input, List<String> options) {
        String lower = input.toLowerCase();
        List<String> matches = new ArrayList<>();
        for (String option : options) {
            if (option.startsWith(lower)) {
                matches.add(option);
            }
        }
        return matches;
    }
}
