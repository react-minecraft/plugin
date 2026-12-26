package com.g4vrk.react.check.decay.impl;

import com.g4vrk.react.check.decay.DecayStrategy;

/**
 * Subtracts a fixed violation amount per decay step, clamped at zero.
 */
public final class LinearDecay implements DecayStrategy {

    private final double amount;

    public LinearDecay(
            final double amount
    ) {

        this.amount = Double.isFinite(amount) && amount >= 0.0D ? amount : 0.0D;

    }

    @Override
    public double decay(final double violations) {

        return Math.max(0.0, violations - amount);

    }

}
