package com.g4vrk.react.check.impl.movement;

import com.g4vrk.react.check.Check;
import com.g4vrk.react.check.decay.DecayStrategy;
import com.g4vrk.react.check.decay.impl.NoDecay;
import com.g4vrk.react.check.info.CheckInfo;
import com.g4vrk.react.player.TrackedPlayerImpl;
import org.jetbrains.annotations.NotNull;

/**
 * Independent debug and bypass target for movement simulation observations.
 */
@CheckInfo(name = "Movement-Simulation", configId = "movement-simulation", experimental = true)
public final class MovementSimulation extends Check {

    public MovementSimulation(final @NotNull TrackedPlayerImpl player) {

        super(player);

    }

    @Override
    public @NotNull DecayStrategy decayStrategy() {

        return NoDecay.INSTANCE;

    }

}
