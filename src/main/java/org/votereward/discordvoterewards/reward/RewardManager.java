package org.votereward.discordvoterewards.reward;

import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.FileConfiguration;
import org.bukkit.configuration.file.YamlConfiguration;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;

public final class RewardManager {
    private final JavaPlugin plugin;
    private final File file;
    private FileConfiguration config;

    public RewardManager(JavaPlugin plugin) {
        this.plugin = plugin;
        this.file = new File(plugin.getDataFolder(), "rewards.yml");
        reload();
    }

    public void reload() {
        config = YamlConfiguration.loadConfiguration(file);
    }

    public List<Reward> rewards() {
        List<Reward> rewards = new ArrayList<>();
        ConfigurationSection section = config.getConfigurationSection("rewards");
        if (section == null) {
            return rewards;
        }
        for (String key : section.getKeys(false)) {
            ConfigurationSection rewardSection = section.getConfigurationSection(key);
            if (rewardSection == null) {
                continue;
            }
            try {
                int id = Integer.parseInt(key);
                RewardType type = RewardType.valueOf(rewardSection.getString("type", "").toUpperCase());
                rewards.add(new Reward(
                    id,
                    type,
                    rewardSection.getItemStack("item"),
                    rewardSection.getInt("amount", 1),
                    rewardSection.getDouble("money"),
                    rewardSection.getString("command", "")
                ));
            } catch (IllegalArgumentException exception) {
                plugin.getLogger().warning("Skipping invalid reward id " + key + ".");
            }
        }
        rewards.sort(Comparator.comparingInt(Reward::id));
        return rewards;
    }

    public Reward addItem(ItemStack item, int amount) {
        int id = nextId();
        ItemStack stored = item.clone();
        stored.setAmount(1);
        config.set("rewards." + id + ".type", RewardType.ITEM.name());
        config.set("rewards." + id + ".item", stored);
        config.set("rewards." + id + ".amount", amount);
        config.set("next-id", id + 1);
        save();
        return new Reward(id, RewardType.ITEM, stored, amount, 0, null);
    }

    public Reward addMoney(double amount) {
        int id = nextId();
        config.set("rewards." + id + ".type", RewardType.MONEY.name());
        config.set("rewards." + id + ".money", amount);
        config.set("next-id", id + 1);
        save();
        return new Reward(id, RewardType.MONEY, null, 0, amount, null);
    }

    public Reward addCommand(String command) {
        int id = nextId();
        config.set("rewards." + id + ".type", RewardType.COMMAND.name());
        config.set("rewards." + id + ".command", command);
        config.set("next-id", id + 1);
        save();
        return new Reward(id, RewardType.COMMAND, null, 0, 0, command);
    }

    public boolean remove(int id) {
        if (!config.contains("rewards." + id)) {
            return false;
        }
        config.set("rewards." + id, null);
        save();
        return true;
    }

    public Optional<Reward> reward(int id) {
        return rewards().stream().filter(reward -> reward.id() == id).findFirst();
    }

    private int nextId() {
        return Math.max(1, config.getInt("next-id", 1));
    }

    private void save() {
        try {
            config.save(file);
        } catch (IOException exception) {
            throw new IllegalStateException("Could not save rewards.yml", exception);
        }
    }
}
