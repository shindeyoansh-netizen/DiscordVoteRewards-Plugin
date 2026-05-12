package org.votereward.discordvoterewards.database;

public record ClaimState(boolean onCooldown, long remainingMillis) {
}
