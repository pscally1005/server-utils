package com.scally.serverutils.loginstreak;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Holds the login streak state for a single player.
 *
 * <p>Players are keyed by {@link UUID} rather than username so that streak history survives a name
 * change. {@link #streakDays} is the current consecutive-day count (minimum 1 once a player has
 * logged in at least once) and {@link #lastLoginDate} is the server calendar date (CT) on which the
 * streak was last advanced.
 */
public final class LoginStreakData {

    private final UUID playerUuid;
    private int streakDays;
    private LocalDate lastLoginDate;

    public LoginStreakData(UUID playerUuid, int streakDays, LocalDate lastLoginDate) {
        this.playerUuid = Objects.requireNonNull(playerUuid, "playerUuid");
        this.streakDays = streakDays;
        this.lastLoginDate = lastLoginDate;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public int getStreakDays() {
        return streakDays;
    }

    public void setStreakDays(int streakDays) {
        this.streakDays = streakDays;
    }

    public LocalDate getLastLoginDate() {
        return lastLoginDate;
    }

    public void setLastLoginDate(LocalDate lastLoginDate) {
        this.lastLoginDate = lastLoginDate;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof LoginStreakData)) {
            return false;
        }
        LoginStreakData that = (LoginStreakData) o;
        return streakDays == that.streakDays
                && playerUuid.equals(that.playerUuid)
                && Objects.equals(lastLoginDate, that.lastLoginDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(playerUuid, streakDays, lastLoginDate);
    }

    @Override
    public String toString() {
        return "LoginStreakData{"
                + "playerUuid=" + playerUuid
                + ", streakDays=" + streakDays
                + ", lastLoginDate=" + lastLoginDate
                + '}';
    }
}
