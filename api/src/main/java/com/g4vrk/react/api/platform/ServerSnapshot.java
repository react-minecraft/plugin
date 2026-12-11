package com.g4vrk.react.api.platform;

import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;

/**
 * Platform-neutral snapshot of the hosting server shown in the server list.
 *
 * @param online           the number of connected players
 * @param max              the configured player limit
 * @param motd             the message of the day, possibly with legacy {@code §} formatting codes
 * @param minecraftVersion the Minecraft version, for example {@code 1.21.4}
 * @param tps              the one-minute ticks per second, or {@code null} when the platform does not report it
 * @param mspt             the average milliseconds per tick, or {@code null} when the platform does not report it
 * @since 2.0.2
 */
@ApiStatus.AvailableSince("2.0")
public record ServerSnapshot(
        int online,
        int max,
        @NotNull String motd,
        @NotNull String minecraftVersion,
        @Nullable Double tps,
        @Nullable Double mspt
) {

    public ServerSnapshot {

        Objects.requireNonNull(motd, "motd");
        Objects.requireNonNull(minecraftVersion, "minecraftVersion");

    }

}
