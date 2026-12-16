package com.g4vrk.react.check.manager;

import com.g4vrk.react.config.ConfigManager;
import com.g4vrk.react.React;
import com.g4vrk.react.api.ReloadObserver;
import com.g4vrk.react.check.Check;
import com.g4vrk.react.check.impl.aim.AimAI;
import com.g4vrk.react.check.impl.movement.MovementSimulation;
import com.g4vrk.react.check.impl.movement.MovementTimer;
import com.g4vrk.react.player.TrackedPlayerImpl;
import com.google.common.collect.ClassToInstanceMap;
import com.google.common.collect.ImmutableClassToInstanceMap;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.List;

/**
 * Holds and reloads all check instances belonging to one tracked player.
 */
public final class CheckManager {

    private final ClassToInstanceMap<Check> checks;

    private final List<Check> checksValues;

    public CheckManager(
            final @NotNull TrackedPlayerImpl player
    ) {

        this.checks = new ImmutableClassToInstanceMap.Builder<Check>()
                .put(AimAI.class, new AimAI(player))
                .put(MovementTimer.class, new MovementTimer(player))
                .put(MovementSimulation.class, new MovementSimulation(player))
                .build();

        this.checksValues = List.copyOf(this.checks.values());

        this.reload();

    }

    public <T extends Check> @Nullable T check(
            final @NotNull Class<T> checkClass
    ) {

        return this.checks.getInstance(checkClass);

    }

    public @NotNull List<Check> checks() {

        return this.checksValues;

    }

    public @Nullable Check check(
            final @NotNull String configId
    ) {

        for (final Check check : checksValues) {
            if (check.id().equalsIgnoreCase(configId)) {
                return check;
            }
        }
        return null;

    }

    public void reload() {

        final ConfigManager configs = React.INSTANCE.configs();
        for (final Check check : checksValues) {
            if (check instanceof final ReloadObserver<?> observer) {
                reload(observer, configs.check(check.id()));
            }
        }

    }

    @SuppressWarnings("unchecked")
    private static <C> void reload(
            final @NotNull ReloadObserver<C> observer,
            final @NotNull Object config
    ) {

        observer.onReload((C) config);

    }

}
