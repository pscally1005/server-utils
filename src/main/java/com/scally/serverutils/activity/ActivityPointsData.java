package com.scally.serverutils.activity;

import java.time.LocalDate;
import java.util.Objects;
import java.util.UUID;

/**
 * Holds the activity points state for a single player.
 *
 * <p>Players are keyed by {@link UUID} rather than username so that points history survives a name
 * change. {@link #monthlyPoints} is the total for the current monthly period (reset at each
 * rollover by {@link ActivityPointsStore}) and {@link #pointsToday} is the number of points
 * earned on {@link #pointsDate} (the server calendar date those points were earned on).
 */
public final class ActivityPointsData {

    public static final int DAILY_CAP = 1000;

    private final UUID playerUuid;
    private int monthlyPoints;
    private int pointsToday;
    private LocalDate pointsDate;

    public ActivityPointsData(UUID playerUuid, int monthlyPoints, int pointsToday, LocalDate pointsDate) {
        this.playerUuid = Objects.requireNonNull(playerUuid, "playerUuid");
        this.monthlyPoints = monthlyPoints;
        this.pointsToday = pointsToday;
        this.pointsDate = pointsDate;
    }

    public UUID getPlayerUuid() {
        return playerUuid;
    }

    public int getMonthlyPoints() {
        return monthlyPoints;
    }

    /** Resets the monthly total to zero; called by the store when a new month begins. */
    public void resetMonthlyPoints() {
        monthlyPoints = 0;
    }

    public int getPointsToday() {
        return pointsToday;
    }

    public LocalDate getPointsDate() {
        return pointsDate;
    }

    /**
     * Attempts to award {@code points} to this player, respecting the daily cap.
     *
     * @param points the points to award
     * @param today the current server calendar date
     * @return the number of points actually awarded (may be less than requested if the daily cap is reached)
     */
    public int awardPoints(int points, LocalDate today) {
        if (!Objects.equals(pointsDate, today)) {
            pointsDate = today;
            pointsToday = 0;
        }

        final int roomLeft = DAILY_CAP - pointsToday;
        final int awarded = Math.min(points, Math.max(roomLeft, 0));
        pointsToday += awarded;
        monthlyPoints += awarded;
        return awarded;
    }

    @Override
    public boolean equals(Object o) {
        if (this == o) {
            return true;
        }
        if (!(o instanceof ActivityPointsData)) {
            return false;
        }
        ActivityPointsData that = (ActivityPointsData) o;
        return monthlyPoints == that.monthlyPoints
                && pointsToday == that.pointsToday
                && playerUuid.equals(that.playerUuid)
                && Objects.equals(pointsDate, that.pointsDate);
    }

    @Override
    public int hashCode() {
        return Objects.hash(playerUuid, monthlyPoints, pointsToday, pointsDate);
    }

    @Override
    public String toString() {
        return "ActivityPointsData{"
                + "playerUuid=" + playerUuid
                + ", monthlyPoints=" + monthlyPoints
                + ", pointsToday=" + pointsToday
                + ", pointsDate=" + pointsDate
                + '}';
    }
}