package com.g4vrk.react.check.impl.movement;

import com.g4vrk.react.check.Check;
import com.g4vrk.react.check.decay.DecayStrategy;
import com.g4vrk.react.check.decay.impl.NoDecay;
import com.g4vrk.react.check.info.CheckInfo;
import com.g4vrk.react.player.TrackedPlayerImpl;
import org.jetbrains.annotations.NotNull;

/**
 * Independent debug and bypass target for movement timer observations.
 */
@CheckInfo(name = "Movement-Timer", configId = "movement-timer", experimental = true)
public final class MovementTimer extends Check {

    public MovementTimer(final @NotNull TrackedPlayerImpl player) {

        super(player);

    }

    @Override
    public @NotNull DecayStrategy decayStrategy() {

        return NoDecay.INSTANCE;

    }

}
