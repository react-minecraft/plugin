package com.g4vrk.react.player.rotation;

import com.g4vrk.react.api.rcp.player.RotationSample;
import com.g4vrk.react.util.math.AngleMath;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.Arrays;

/**
 * The rotations of one player, kept as plain floats.
 *
 * <p>The history is a flat ring buffer of {@link RotationSample#STRIDE} floats per sample.
 * Even a history of one sample keeps two slots so that the previous rotation is available.</p>
 *
 * <p>Every method is thread-safe; the packet thread writes, check and RCP threads read.</p>
 */
@ApiStatus.Internal
public final class RotationData {

    private final int capacity;
    private final int slots;
    private final float[] history;
    private int head;
    private int size;

    public RotationData(final int capacity) {

        if (capacity <= 0 || capacity > Integer.MAX_VALUE / RotationSample.STRIDE) {
            throw new IllegalArgumentException("invalid rotation history capacity");
        }
        this.capacity = capacity;
        this.slots = Math.max(capacity, 2);
        this.history = new float[this.slots * RotationSample.STRIDE];

    }

    /**
     * Records a rotation and moves the previous one back.
     *
     * @param yaw   the yaw of the movement packet, in degrees
     * @param pitch the pitch of the movement packet, in degrees
     */
    public void push(final float yaw, final float pitch) {

        push(yaw, pitch, null);

    }

    /**
     * Records a rotation and optionally copies that exact sample into a caller-owned buffer.
     *
     * @param yaw    the yaw of the movement packet, in degrees
     * @param pitch  the pitch of the movement packet, in degrees
     * @param sample a buffer of at least {@link RotationSample#STRIDE} floats, or {@code null}
     */
    public synchronized void push(final float yaw, final float pitch, final float @Nullable [] sample) {

        if (sample != null && sample.length < RotationSample.STRIDE) {
            throw new IllegalArgumentException("rotation sample buffer is too small");
        }

        final float normalizedYaw = AngleMath.normalizeAngle(yaw);
        final float normalizedPitch = AngleMath.normalizeAngle(pitch);
        float deltaYaw = 0F;
        float deltaPitch = 0F;
        float jerkYaw = 0F;
        float jerkPitch = 0F;
        if (this.size != 0) {
            final int last = offset(1);
            deltaYaw = AngleMath.normalizeDelta(normalizedYaw - this.history[last + RotationSample.YAW]);
            deltaPitch = AngleMath.normalizeDelta(normalizedPitch - this.history[last + RotationSample.PITCH]);
            jerkYaw = AngleMath.calculateAcceleration(deltaYaw, this.history[last + RotationSample.DELTA_YAW]);
            jerkPitch = AngleMath.calculateAcceleration(deltaPitch, this.history[last + RotationSample.DELTA_PITCH]);
        }

        final int offset = this.head * RotationSample.STRIDE;
        this.history[offset + RotationSample.PITCH] = normalizedPitch;
        this.history[offset + RotationSample.YAW] = normalizedYaw;
        this.history[offset + RotationSample.DELTA_PITCH] = deltaPitch;
        this.history[offset + RotationSample.DELTA_YAW] = deltaYaw;
        this.history[offset + RotationSample.JERK_PITCH] = jerkPitch;
        this.history[offset + RotationSample.JERK_YAW] = jerkYaw;
        this.history[offset + RotationSample.GCD_ERROR_PITCH] = AngleMath.calculateGCDError(deltaPitch);
        this.history[offset + RotationSample.GCD_ERROR_YAW] = AngleMath.calculateGCDError(deltaYaw);

        if (sample != null) {
            System.arraycopy(this.history, offset, sample, 0, RotationSample.STRIDE);
        }

        this.head++;
        if (this.head == this.slots) {
            this.head = 0;
        }
        if (this.size < this.slots) {
            this.size++;
        }

    }

    /**
     * Copies the rotation recorded last.
     *
     * @return the current sample, or {@code null} before the first rotation
     */
    public synchronized float @Nullable [] current() {

        return this.size == 0 ? null : copySample(1);

    }

    /**
     * Copies the rotation recorded before {@link #current()}.
     *
     * @return the previous sample, or {@code null} when there is none
     */
    public synchronized float @Nullable [] previous() {

        return this.size < 2 ? null : copySample(2);

    }

    /**
     * Copies the history, oldest first.
     *
     * @return one flat array of {@link RotationSample#STRIDE} floats per rotation
     */
    public synchronized float @NotNull [] history() {

        final int count = Math.min(this.size, this.capacity);
        final float @NotNull [] out = new float[count * RotationSample.STRIDE];
        final int start = offset(count);
        final int tailLength = Math.min(out.length, this.history.length - start);
        System.arraycopy(this.history, start, out, 0, tailLength);
        if (tailLength < out.length) {
            System.arraycopy(this.history, 0, out, tailLength, out.length - tailLength);
        }

        return out;

    }

    /**
     * Counts the rotations kept.
     *
     * @return how many rotations the history holds
     */
    public synchronized int historySize() {

        return Math.min(this.size, this.capacity);

    }

    /**
     * Counts the rotations the history can keep.
     *
     * @return the capacity
     */
    public int historyCapacity() {

        return this.capacity;

    }

    /**
     * Drops every rotation.
     */
    public synchronized void clear() {

        this.head = 0;
        this.size = 0;

    }

    private float @NotNull [] copySample(final int distance) {

        final int start = offset(distance);
        return Arrays.copyOfRange(this.history, start, start + RotationSample.STRIDE);

    }

    private int offset(final int distance) {

        final int index = this.head - distance;
        return (index < 0 ? index + this.slots : index) * RotationSample.STRIDE;

    }

}
