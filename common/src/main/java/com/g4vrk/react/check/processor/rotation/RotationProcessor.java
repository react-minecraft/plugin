package com.g4vrk.react.check.processor.rotation;

import com.g4vrk.react.api.rcp.player.RotationSample;
import com.g4vrk.react.check.impl.aim.AimAI;
import com.g4vrk.react.player.TrackedPlayerImpl;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

/**
 * Records one movement packet as a rotation and hands the new sample to the aim check.
 *
 * <p>Each packet thread reuses a sample buffer so a concurrent reset cannot change the sample
 * while an RCP reads it.</p>
 */
@ApiStatus.Internal
public final class RotationProcessor {

    private volatile @Nullable ThreadLocal<float[]> sample = new ThreadLocal<>();

    public void process(
            final @NotNull TrackedPlayerImpl player,
            final float yaw,
            final float pitch
    ) {

        final @Nullable ThreadLocal<float[]> local = this.sample;
        if (local == null || !Float.isFinite(yaw) || !Float.isFinite(pitch)) {
            return;
        }

        float[] current = local.get();
        if (current == null) {
            current = new float[RotationSample.STRIDE];
            local.set(current);
        }
        player.rotationData().push(yaw, pitch, current);

        final @Nullable AimAI check = player.check(AimAI.class);
        if (check != null) {
            check.onRotation(current);
        }

    }

    public void close() {

        final @Nullable ThreadLocal<float[]> current = this.sample;
        this.sample = null;
        if (current != null) {
            current.remove();
        }

    }

}
