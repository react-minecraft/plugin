package com.g4vrk.react.api.event.player;

import com.g4vrk.react.api.event.Event;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;

import java.util.Objects;

/**
 * Posted after a player session joins and is attached to React.
 */
@ApiStatus.AvailableSince("2.0")
public final class PlayerJoinEvent extends Event {

    private final PlatformPlayer player;

    /**
     * Creates the event.
     *
     * @param player the player that joined
     */
    public PlayerJoinEvent(
            final @NotNull PlatformPlayer player
    ) {

        this.player = Objects.requireNonNull(player, "player");

    }

    /**
     * Gives the joining player.
     *
     * @return the joining player
     */
    public @NotNull PlatformPlayer player() {

        return player;

    }

}
