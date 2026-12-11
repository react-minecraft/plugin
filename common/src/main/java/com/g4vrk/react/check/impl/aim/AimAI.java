package com.g4vrk.react.check.impl.aim;

import com.g4vrk.react.config.model.AimAIConfig;
import com.g4vrk.react.React;
import com.g4vrk.react.api.ReloadObserver;
import com.g4vrk.react.api.channel.registry.BuiltinChannelRegistry;
import com.g4vrk.react.api.event.channel.MonitorEvent;
import com.g4vrk.react.api.event.check.InferenceResultEvent;
import com.g4vrk.react.api.rcp.verdict.InferenceResult;
import com.g4vrk.react.check.Check;
import com.g4vrk.react.check.decay.DecayStrategy;
import com.g4vrk.react.check.decay.impl.LinearDecay;
import com.g4vrk.react.check.decay.impl.NoDecay;
import com.g4vrk.react.check.info.CheckInfo;
import com.g4vrk.react.color.ProbabilityColor;
import com.g4vrk.react.event.SimpleEventDispatcher;
import com.g4vrk.react.history.entry.InferenceHistoryEntry;
import com.g4vrk.react.player.TrackedPlayerImpl;
import com.g4vrk.react.rcp.RCPHost;
import com.g4vrk.react.text.MiniTextFormatter;
import com.g4vrk.react.util.ProbabilityFormatter;
import org.jetbrains.annotations.NotNull;

/**
 * The aim check. It runs no model itself: RCPs read the player's rotations and hand
 * their results back, and this check turns each result into alerts, violations and history.
 */
@CheckInfo(
        name = "Aim-AI",
        configId = "aim-ai"
)
public final class AimAI extends Check implements ReloadObserver<AimAIConfig> {

    public static final double DECISION_THRESHOLD = 0.9D;

    private volatile DecayStrategy decayStrategy = NoDecay.INSTANCE;

    public AimAI(final @NotNull TrackedPlayerImpl player) {

        super(player);

    }

    @Override
    public void onReload(final @NotNull AimAIConfig config) {

        this.decayStrategy = new LinearDecay(config.decay().amount());

        final RCPHost host = React.INSTANCE.rcpHost();
        if (host != null) {
            host.reload(player);
        }

    }

    @Override
    public @NotNull DecayStrategy decayStrategy() {

        return this.decayStrategy;

    }

    public void onRotation(final float @NotNull [] sample) {

        final RCPHost host = React.INSTANCE.rcpHost();
        if (host != null && player.dataReady() && !player.rotationBypassed(id())) {
            host.rotation(player, sample);
        }

    }

    public void onResult(
            final long generation,
            final @NotNull InferenceResult result
    ) {

        if (!player.online() || !active() || !player.isInferenceCurrent(generation)) {
            return;
        }

        final double probability = result.probability();
        final double threshold = DECISION_THRESHOLD;
        final double violationsBefore = violations();

        String details = null;
        boolean alerted = false;
        if (isFlagged(probability)) {
            if (debugEnabled()) {
                debug("Flagged (" + result.displayName() + "): " + probability + " >= " + threshold);
            }
            details = formatDetails(probability, result.displayName());
            if (fail(1, details, generation) && player.isInferenceCurrent(generation)) {
                alerted = alertPublished(details);
            }
        } else {
            if (debugEnabled()) {
                debug("Reward (" + result.displayName() + "): " + probability + " < " + threshold);
            }
            if (player.isInferenceCurrent(generation)) {
                reward();
            }
        }

        if (!player.isInferenceCurrent(generation)) {
            return;
        }

        final SimpleEventDispatcher events = React.INSTANCE.events();
        if (!BuiltinChannelRegistry.MONITOR.recipients().isEmpty() || events.hasListeners(MonitorEvent.class)) {
            if (details == null) {
                details = formatDetails(probability, result.displayName());
            }
            monitor(details, alerted);
        }

        final InferenceHistoryEntry entry = new InferenceHistoryEntry(
                this,
                probability,
                result.modelId(),
                result.runId(),
                threshold,
                true,
                violationsBefore,
                violations()
        );

        player.inferenceHistory().add(entry);

        if (events.hasListeners(InferenceResultEvent.class)) {
            events.post(new InferenceResultEvent(this, probability, entry.timestamp()));
        }

    }

    private static @NotNull String formatDetails(
            final double probability,
            final @NotNull String displayName
    ) {

        return "<color:" + ProbabilityColor.color(probability).asHexString() + ">"
                + ProbabilityFormatter.format(probability)
                + " (" + MiniTextFormatter.escape(displayName) + ")"
                + "</color>";

    }

    public static boolean isFlagged(final double probability) {

        return probability >= DECISION_THRESHOLD;
    }

}
