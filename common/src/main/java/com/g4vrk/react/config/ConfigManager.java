package com.g4vrk.react.config;

import com.g4vrk.react.api.config.ConfigFile;
import com.g4vrk.react.config.migration.ReactConfigMigration;
import com.g4vrk.react.config.model.ActionsConfig;
import com.g4vrk.react.config.model.AimAIConfig;
import com.g4vrk.react.config.model.CheckConfig;
import com.g4vrk.react.config.model.HistoryConfig;
import com.g4vrk.react.config.model.MainConfig;
import com.g4vrk.react.config.model.MovementConfig;
import com.g4vrk.react.storage.config.DatabaseType;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.spongepowered.configurate.ConfigurateException;
import org.spongepowered.configurate.ConfigurationNode;

import java.nio.file.Path;
import java.util.Map;

/**
 * The plugin's own files in {@code plugins/React}, loaded together on start and on reload.
 *
 * <p>Defaults come from the language folder in the jar, e.g. {@code ru/actions.yml}.</p>
 */
public final class ConfigManager {

    private final Path directory;
    private final String language;
    private final Logger logger;

    private final ConfigFile<MainConfig> mainFile;
    private final ConfigFile<ActionsConfig> actionsFile;
    private final ConfigFile<HistoryConfig> historyFile;
    private final ConfigFile<ConfigurationNode> punishmentsFile;
    private final ConfigFile<ConfigurationNode> databaseFile;
    private final ConfigFile<AimAIConfig> aimAIFile;
    private final ConfigFile<MovementConfig> movementTimerFile;
    private final ConfigFile<MovementConfig> movementSimulationFile;

    private volatile MainConfig main;
    private volatile ActionsConfig actions;
    private volatile HistoryConfig history;
    private volatile ConfigurationNode punishments;
    private volatile ConfigurationNode database;
    private volatile ConfigurationNode databaseType;
    private volatile Map<String, CheckConfig> checks;

    public ConfigManager(
            final @NotNull Path directory,
            final @NotNull String language,
            final @NotNull Logger logger
    ) {

        this.directory = directory;
        this.language = language;
        this.logger = logger;

        this.mainFile = file(MainConfig.class, "main-config.yml").migrations(ReactConfigMigration.main()).build();
        this.actionsFile = file(ActionsConfig.class, "actions.yml").migrations(ReactConfigMigration.actions(directory, logger)).build();
        this.historyFile = file(HistoryConfig.class, "history.yml").migrations(ReactConfigMigration.history(language)).build();
        this.punishmentsFile = file(ConfigurationNode.class, "punishments.yml").keepMissing()
                .migrations(ReactConfigMigration.punishments()).build();
        this.databaseFile = file(ConfigurationNode.class, "database.yml").build();
        this.aimAIFile = file(AimAIConfig.class, "checks/aim-ai.yml").migrations(ReactConfigMigration.aimAi()).build();
        this.movementTimerFile = file(MovementConfig.class, "checks/movement-timer.yml").build();
        this.movementSimulationFile = file(MovementConfig.class, "checks/movement-simulation.yml").build();

    }

    private <T> ConfigFile.@NotNull Builder<T> file(
            final @NotNull Class<T> type,
            final @NotNull String name
    ) {

        return ConfigFile.builder(type)
                .path(directory.resolve(name))
                .defaults(ConfigManager.class.getClassLoader(), language + "/" + name)
                .logger(logger);

    }

    /**
     * Reads every file. Nothing is replaced unless all of them load.
     */
    public void load() throws ConfigurateException {

        final ActionsConfig actions = EnvironmentConfig.load(actionsFile, ActionsConfig.class, "actions");
        final MainConfig main = EnvironmentConfig.load(mainFile, MainConfig.class, "main");
        final HistoryConfig history = EnvironmentConfig.load(historyFile, HistoryConfig.class, "history");
        final ConfigurationNode punishments = EnvironmentConfig.node(punishmentsFile, "punishments");
        final ConfigurationNode database = EnvironmentConfig.node(databaseFile, "database");
        final String typeFile = "database/" + DatabaseType.parse(database.node("type").getString("sqlite")).configName();
        final ConfigurationNode databaseType = EnvironmentConfig.node(file(ConfigurationNode.class, typeFile).build(), "database-driver");
        final AimAIConfig aimAI = EnvironmentConfig.load(aimAIFile, AimAIConfig.class, "aim-ai");
        final MovementConfig timer = EnvironmentConfig.load(movementTimerFile, MovementConfig.class, "movement-timer");
        final MovementConfig simulation = EnvironmentConfig.load(movementSimulationFile, MovementConfig.class, "movement-simulation");

        this.main = main;
        this.actions = actions;
        this.history = history;
        this.punishments = punishments;
        this.database = database;
        this.databaseType = databaseType;
        this.checks = Map.of("aim-ai", aimAI, "movement-timer", timer, "movement-simulation", simulation);

    }

    public @NotNull MainConfig main() {

        return main;

    }

    public @NotNull ActionsConfig actions() {

        return actions;

    }

    public @NotNull HistoryConfig history() {

        return history;

    }

    public @NotNull Map<String, CheckConfig> checks() {

        return checks;

    }

    public @NotNull ConfigurationNode punishments() {

        return punishments;

    }

    public @NotNull ConfigurationNode database() {

        return database;

    }

    /**
     * The file of the database picked by {@code type} in {@code database.yml}.
     */
    public @NotNull ConfigurationNode databaseType() {

        return databaseType;

    }

    /**
     * The settings of a check by its {@code configId}.
     */
    public @NotNull CheckConfig check(
            final @NotNull String configId
    ) {

        final CheckConfig config = checks.get(configId);
        if (config == null) {
            throw new IllegalStateException("Missing configuration for check '" + configId + "'");
        }
        return config;

    }

}
