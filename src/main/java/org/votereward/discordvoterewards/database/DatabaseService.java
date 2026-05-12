package org.votereward.discordvoterewards.database;

import com.zaxxer.hikari.HikariConfig;
import com.zaxxer.hikari.HikariDataSource;
import org.bukkit.OfflinePlayer;
import org.bukkit.plugin.java.JavaPlugin;

import java.io.File;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public final class DatabaseService {
    private final JavaPlugin plugin;
    private final ExecutorService executor = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "DiscordVoteRewards-Database");
        thread.setDaemon(true);
        return thread;
    });
    private HikariDataSource dataSource;

    public DatabaseService(JavaPlugin plugin) {
        this.plugin = plugin;
    }

    public void start() {
        File file = new File(plugin.getDataFolder(), "database.db");
        HikariConfig config = new HikariConfig();
        config.setJdbcUrl("jdbc:sqlite:" + file.getAbsolutePath());
        config.setMaximumPoolSize(1);
        config.setPoolName("DiscordVoteRewardsSQLite");
        config.addDataSourceProperty("foreign_keys", "true");
        dataSource = new HikariDataSource(config);
        executeSchema();
    }

    private void executeSchema() {
        CompletableFuture.runAsync(() -> {
            try (Connection connection = dataSource.getConnection(); Statement statement = connection.createStatement()) {
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS claims (
                        discord_user_id TEXT PRIMARY KEY,
                        player_uuid TEXT NOT NULL,
                        player_name TEXT NOT NULL,
                        last_claim INTEGER NOT NULL
                    )
                    """);
                statement.executeUpdate("""
                    CREATE TABLE IF NOT EXISTS player_votes (
                        player_uuid TEXT PRIMARY KEY,
                        player_name TEXT NOT NULL,
                        votes INTEGER NOT NULL DEFAULT 0
                    )
                    """);
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not initialize SQLite database", exception);
            }
        }, executor).join();
    }

    public CompletableFuture<ClaimState> getClaimState(String discordUserId, Duration cooldown) {
        return CompletableFuture.supplyAsync(() -> {
            long now = System.currentTimeMillis();
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement("SELECT last_claim FROM claims WHERE discord_user_id = ?")) {
                statement.setString(1, discordUserId);
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        return new ClaimState(false, 0);
                    }
                    long lastClaim = result.getLong("last_claim");
                    long remaining = cooldown.toMillis() - (now - lastClaim);
                    return new ClaimState(remaining > 0, Math.max(remaining, 0));
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not read cooldown", exception);
            }
        }, executor);
    }

    public CompletableFuture<Void> recordClaim(String discordUserId, UUID playerUuid, String playerName) {
        return CompletableFuture.runAsync(() -> {
            long now = System.currentTimeMillis();
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement claim = connection.prepareStatement("""
                    INSERT INTO claims(discord_user_id, player_uuid, player_name, last_claim)
                    VALUES(?, ?, ?, ?)
                    ON CONFLICT(discord_user_id) DO UPDATE SET
                        player_uuid = excluded.player_uuid,
                        player_name = excluded.player_name,
                        last_claim = excluded.last_claim
                    """);
                     PreparedStatement votes = connection.prepareStatement("""
                    INSERT INTO player_votes(player_uuid, player_name, votes)
                    VALUES(?, ?, 1)
                    ON CONFLICT(player_uuid) DO UPDATE SET
                        player_name = excluded.player_name,
                        votes = votes + 1
                    """)) {
                    claim.setString(1, discordUserId);
                    claim.setString(2, playerUuid.toString());
                    claim.setString(3, playerName);
                    claim.setLong(4, now);
                    claim.executeUpdate();

                    votes.setString(1, playerUuid.toString());
                    votes.setString(2, playerName);
                    votes.executeUpdate();
                    connection.commit();
                } catch (SQLException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not record claim", exception);
            }
        }, executor);
    }

    public CompletableFuture<ClaimState> attemptClaim(String discordUserId, UUID playerUuid, String playerName, Duration cooldown) {
        return CompletableFuture.supplyAsync(() -> {
            long now = System.currentTimeMillis();
            try (Connection connection = dataSource.getConnection()) {
                connection.setAutoCommit(false);
                try (PreparedStatement select = connection.prepareStatement("SELECT last_claim FROM claims WHERE discord_user_id = ?");
                     PreparedStatement claim = connection.prepareStatement("""
                    INSERT INTO claims(discord_user_id, player_uuid, player_name, last_claim)
                    VALUES(?, ?, ?, ?)
                    ON CONFLICT(discord_user_id) DO UPDATE SET
                        player_uuid = excluded.player_uuid,
                        player_name = excluded.player_name,
                        last_claim = excluded.last_claim
                    """);
                     PreparedStatement votes = connection.prepareStatement("""
                    INSERT INTO player_votes(player_uuid, player_name, votes)
                    VALUES(?, ?, 1)
                    ON CONFLICT(player_uuid) DO UPDATE SET
                        player_name = excluded.player_name,
                        votes = votes + 1
                    """)) {
                    select.setString(1, discordUserId);
                    try (ResultSet result = select.executeQuery()) {
                        if (result.next()) {
                            long remaining = cooldown.toMillis() - (now - result.getLong("last_claim"));
                            if (remaining > 0) {
                                connection.rollback();
                                return new ClaimState(true, remaining);
                            }
                        }
                    }

                    claim.setString(1, discordUserId);
                    claim.setString(2, playerUuid.toString());
                    claim.setString(3, playerName);
                    claim.setLong(4, now);
                    claim.executeUpdate();

                    votes.setString(1, playerUuid.toString());
                    votes.setString(2, playerName);
                    votes.executeUpdate();
                    connection.commit();
                    return new ClaimState(false, 0);
                } catch (SQLException exception) {
                    connection.rollback();
                    throw exception;
                } finally {
                    connection.setAutoCommit(true);
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not attempt claim", exception);
            }
        }, executor);
    }

    public CompletableFuture<Integer> votes(UUID playerUuid) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement("SELECT votes FROM player_votes WHERE player_uuid = ?")) {
                statement.setString(1, playerUuid.toString());
                try (ResultSet result = statement.executeQuery()) {
                    return result.next() ? result.getInt("votes") : 0;
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not read votes", exception);
            }
        }, executor);
    }

    public CompletableFuture<Long> cooldownRemaining(OfflinePlayer player, Duration cooldown) {
        return CompletableFuture.supplyAsync(() -> {
            try (Connection connection = dataSource.getConnection();
                 PreparedStatement statement = connection.prepareStatement("SELECT MAX(last_claim) AS last_claim FROM claims WHERE player_uuid = ?")) {
                statement.setString(1, player.getUniqueId().toString());
                try (ResultSet result = statement.executeQuery()) {
                    if (!result.next()) {
                        return 0L;
                    }
                    long lastClaim = result.getLong("last_claim");
                    return Math.max(cooldown.toMillis() - (System.currentTimeMillis() - lastClaim), 0);
                }
            } catch (SQLException exception) {
                throw new IllegalStateException("Could not read cooldown", exception);
            }
        }, executor);
    }

    public void shutdown() {
        executor.shutdown();
        if (dataSource != null) {
            dataSource.close();
        }
    }
}
