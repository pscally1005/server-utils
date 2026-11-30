# Login Streak Feature Design

**Branch:** `feature/login-streak` (created from `main`)
**Status:** Design only — no implementation yet

## 1. Overview

Add a `login-streak` feature to the `server-utils` Paper plugin. When a player logs in, the server sends them a welcome message showing their current consecutive-day login streak:

```
Welcome, <username>! You are now on a <X> day streak!
```

The streak is tracked per player, persisted to disk so it survives server restarts, and calculated using the server's local time (CT).

## 2. Requirements

| # | Requirement |
|---|-------------|
| R1 | On player login, send the streak welcome message to that player. |
| R2 | Message format: `Welcome, <username>! You are now on a <X> day streak!` |
| R3 | Streak is tracked per player (keyed by UUID, not username, since names can change). |
| R4 | Streak data persists across server restarts. |
| R5 | Date math uses server time (CT). Players are in PT and ET; neither plays within 2 hours of midnight, so date "rounding" at the server date boundary is acceptable. |
| R6 | A streak increments on consecutive calendar days; a gap resets it to 1. Logging in twice in the same day does not increment twice. |
| R7 | Follow existing codebase conventions (Java 21, Maven, YamlConfiguration persistence, plugin.yml registration, JUnit 5 + MockBukkit tests). |

## 3. Design

### 3.1 Data model

A small value object representing one player's streak state:

```java
package com.scally.serverutils.loginstreak;

public final class LoginStreakData {
    private final UUID playerUuid;
    private int streakDays;
    private LocalDate lastLoginDate; // server date (CT) of most recent counted login
    // getters / setters / constructor
}
```

- `playerUuid` — immutable identity. Usernames can change; UUIDs cannot.
- `streakDays` — current consecutive-day count (minimum 1 once a player has logged in at least once).
- `lastLoginDate` — the server calendar date (CT) on which the streak was last advanced. Used to decide whether the current login is "today", "yesterday", or "older".

### 3.2 Persistence store (`LoginStreakStore`)

Modeled directly on the existing `SavedDistributionStore` (`distribution.yml` pattern):

- File: `<data-folder>/login-streaks.yml`
- In-memory cache: `Map<UUID, LoginStreakData>`
- Methods: `load()`, `save()`, `get(UUID)`, `putOrUpdate(UUID, LoginStreakData)`, plus helpers for incrementing/resetting.
- `load()` is called in `ServerUtils.onEnable()`; `save()` is called after every streak mutation (and again in `onDisable()` as a safety net).

YAML shape (hand-written example):

```yaml
players:
  <uuid-string>:
    streak-days: 5
    last-login-date: "2026-11-29"
```

Why save on every mutation rather than only in `onDisable()`: with only 2 players and a single-file write per login, the cost is negligible, and it guards against data loss if the server crashes between logins.

### 3.3 Event listener (`LoginStreakListener`)

A new Bukkit `Listener` — the codebase currently has none, so this introduces the pattern. Register it in `ServerUtils.onEnable()` via `getServer().getPluginManager().registerEvents(...)`.

Use `PlayerJoinEvent` (fires after the player has fully joined, so we can safely send them a message and we know their display name).

Handler flow, per login:

1. Read `event.getPlayer().getUniqueId()` and `getName()`.
2. Compute `today = LocalDate.now(ZoneId.of("America/Chicago"))` — the server's CT calendar date.  
   *Rationale:* `LocalDate.now()` uses the JVM default timezone, which is the server's timezone (CT). Explicitly specifying `America/Chicago` makes the intent clear and immune to JVM TZ drift.
3. Load the player's `LoginStreakData` from the store (absent = first-ever login).
4. Apply transition rules (see §3.4) to compute the new streak and update `lastLoginDate = today`.
5. Persist via `store.save()`.
6. Send the message: `Welcome, <name>! You are now on a <streak> day streak!`

### 3.4 Streak transition rules

Let `today` = current server date (CT), `last` = stored `lastLoginDate` (or `null` if never seen), `streak` = stored streak (or `0`).

| Condition | New streak | New `lastLoginDate` | Notes |
|-----------|-----------|---------------------|-------|
| `last == null` | `1` | `today` | First-ever login |
| `last == today` | `streak` (unchanged) | `today` | Already logged in today; no double count |
| `last == today.minusDays(1)` | `streak + 1` | `today` | Consecutive day |
| `last < today.minusDays(1)` | `1` | `today` | Gap — streak resets |

There is no `last > today` case under normal operation (clocks don't go backward); if it ever occurs, treat it as a reset to be safe.

### 3.5 Time handling & the "rounding" assumption

- All date boundaries use the server's CT date.
- The user noted neither player logs in within 2 hours of midnight. Because we compare whole calendar dates (`LocalDate`), a player logging in at 23:50 CT and again at 00:10 CT the next calendar day would still count as consecutive. That is acceptable per the stated assumption.
- Daylight Savings: `ZoneId.of("America/Chicago")` handles CDT/CST transitions automatically, so a "day" remains one calendar date.

### 3.6 Registration

**`ServerUtils.onEnable()`** — add:

```java
final LoginStreakStore loginStreakStore = new LoginStreakStore(getDataFolder());
loginStreakStore.load();
getServer().getPluginManager().registerEvents(new LoginStreakListener(loginStreakStore), this);
```

**`ServerUtils.onDisable()`** — add:

```java
loginStreakStore.save(); // best-effort flush on shutdown
```

**`plugin.yml`** — no new commands are strictly required for the core feature. Add nothing, or add an optional `/streak` command later as a non-blocking enhancement (see §6).

## 4. Example walkthrough

Player "Steve" (PT) logs in Monday at 17:00 CT:

- Store empty → first login → streak = 1, last = Monday
- Message: `Welcome, Steve! You are now on a 1 day streak!`

Steve logs in again Monday at 20:00 CT:

- `last == today` → streak unchanged = 1
- Message: `Welcome, Steve! You are now on a 1 day streak!`

Steve logs in Tuesday at 18:00 CT:

- `last == yesterday` → streak = 2, last = Tuesday
- Message: `Welcome, Steve! You are now on a 2 day streak!`

Steve skips Wednesday, logs in Thursday:

- `last (Tuesday) < yesterday (Wednesday)` → streak = 1, last = Thursday
- Message: `Welcome, Steve! You are now on a 1 day streak!`

Brother "Pat" (ET) has an independent streak tracked under his own UUID.

## 5. Edge cases & assumptions

- **Username changes:** Keying by UUID means streak history survives a rename.
- **First login ever:** Streak starts at 1 (not 0), so the message always reads "...on a 1 day streak!" at minimum.
- **Same-day multiple logins:** Counted once.
- **Server restart between logins:** Data survives via `login-streaks.yml`.
- **Clock/midnight:** Players are in PT and ET and avoid playing within 2 hours of midnight CT, so calendar-date comparisons are treated as reliable. If this assumption ever breaks, we can switch to comparing `LocalDate` against an explicit "day start" instant instead of naive dates.
- **Concurrency:** `PlayerJoinEvent` runs on the main thread; `YamlConfiguration.save()` is a small, synchronous file write. No locking needed at this scale (2 players).

## 6. Testing plan

Unit tests (JUnit 5 + MockBukkit), following the existing `SavedDistributionStoreTest` style:

1. `LoginStreakStoreTest`
   - `saveAndLoad_roundTrip`: persist a streak, reload from a new store instance, assert equality.
   - `get_returnsNullForUnknownPlayer`.
   - `lastLoginDate` serialization round-trip (`LocalDate` → `String` → `LocalDate`).

2. `LoginStreakListenerTest` (MockBukkit)
   - `firstLogin_streakIsOne`: mock a `PlayerJoinEvent`, assert message contains "1 day streak".
   - `sameDayLogin_streakUnchanged`: two joins on the same server date → streak stays 1.
   - `consecutiveDayLogin_streakIncrements`: join on day N, then day N+1 → streak 2.
   - `gapLogin_streakResets`: join on day N, then N+2 → streak resets to 1.
   - `usesServerTimezone`: verify `LocalDate.now(ZoneId.of("America/Chicago"))` is used rather than the test JVM's default timezone.

3. `ServerUtilsTest` (optional): assert the listener and store are wired in `onEnable()`.

## 7. Files to create / modify

| File | Action |
|------|--------|
| `src/main/java/com/scally/serverutils/loginstreak/LoginStreakData.java` | New — value object |
| `src/main/java/com/scally/serverutils/loginstreak/LoginStreakStore.java` | New — YAML persistence |
| `src/main/java/com/scally/serverutils/loginstreak/LoginStreakListener.java` | New — `PlayerJoinEvent` handler |
| `src/main/java/com/scally/serverutils/ServerUtils.java` | Modify — wire store + listener in `onEnable()`, save in `onDisable()` |
| `src/main/resources/plugin.yml` | No change required for core feature (or add `/streak` later) |
| `src/test/java/com/scally/serverutils/loginstreak/LoginStreakStoreTest.java` | New |
| `src/test/java/com/scally/serverutils/loginstreak/LoginStreakListenerTest.java` | New |

## 8. Out of scope / future enhancements

- `/streak` command to check your own (or another player's) streak without logging out.
- Streak leaderboard / top streaks.
- Milestone rewards or server-wide broadcast on long streaks (e.g., 30-day).
- Timezone-aware per-player dates (currently server CT for everyone, by design).

## 9. Open questions (to confirm before implementing)

1. Should the welcome message use `ChatColor` (e.g., green/yellow), matching `ChatMessageUtils.sendSuccess` style?
2. Should streak saves be synchronous on the main thread (simple, fine for 2 players) or offloaded to an async task?
3. Is an optional `/streak` command desired in this PR, or should it stay message-only?


