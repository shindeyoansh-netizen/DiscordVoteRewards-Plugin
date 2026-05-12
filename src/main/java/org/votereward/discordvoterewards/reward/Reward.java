package org.votereward.discordvoterewards.reward;

import org.bukkit.inventory.ItemStack;

public record Reward(int id, RewardType type, ItemStack item, int amount, double money, String command) {
    public String description() {
        return switch (type) {
            case ITEM -> "Item x" + amount + " (" + item.getType() + ")";
            case MONEY -> "Money $" + money;
            case COMMAND -> "Command /" + command;
        };
    }
}
