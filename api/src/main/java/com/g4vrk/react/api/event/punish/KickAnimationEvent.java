package com.g4vrk.react.api.event.punish;

import com.g4vrk.react.api.event.Event;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Objects;
import java.util.function.Consumer;

/**
 * Offers an optional visual delay for a kick already approved by a punishment rule.
 * The core owns the command, player identity and timeout. Cancelling a rule belongs
 * in CheckPunishEvent, before this event is posted.
 */
@ApiStatus.AvailableSince("2.0.9")
public final class KickAnimationEvent extends Event {

    private final PlatformPlayer player;
    private final String reason;
    private Consumer<Runnable> animation;

    public KickAnimationEvent(
            final @NotNull PlatformPlayer player,
            final @NotNull String reason
    ) {

        this.player = player;
        this.reason = reason;

    }

    public @NotNull PlatformPlayer player() {

        return this.player;

    }

    public @NotNull String reason() {

        return this.reason;

    }

    /**
     * Reserves playback for the first provider. Start work inside the supplied
     * callback and run its argument at impact. The callback runs after dispatch.
     *
     * @return true if this provider was selected
     */
    public boolean offer(
            final @NotNull Consumer<Runnable> playback
    ) {

        if (this.animation != null) {
            return false;
        }
        this.animation = Objects.requireNonNull(playback);
        return true;

    }

    public @Nullable Consumer<Runnable> animation() {

        return this.animation;

    }

}
