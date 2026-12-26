package com.g4vrk.react.bukkit;

import com.cryptomorin.xseries.XSound;
import com.g4vrk.react.api.platform.AimSnapshot;
import com.g4vrk.react.api.platform.ServerSnapshot;
import com.g4vrk.react.api.platform.player.PlatformPlayer;
import com.g4vrk.react.api.platform.sender.PlatformSender;
import com.g4vrk.react.api.rcp.capture.PacketCapture;
import com.g4vrk.react.api.rcp.player.registry.RCPPlayerRegistry;
import com.g4vrk.react.bukkit.capture.BukkitPacketCapture;
import com.g4vrk.react.bukkit.command.BukkitCommandBridge;
import com.g4vrk.react.bukkit.listener.BukkitListenerBridge;
import com.g4vrk.react.bukkit.placeholder.ReactPlaceholderExpansion;
import com.g4vrk.react.bukkit.reboot.PluginReboot;
import com.g4vrk.react.bukkit.sender.BukkitPlatformPlayer;
import com.g4vrk.react.bukkit.sender.BukkitPlatformSender;
import com.g4vrk.react.bukkit.util.BukkitBedrockDetector;
import com.g4vrk.react.bukkit.util.BukkitEntityRegion;
import com.g4vrk.react.bukkit.util.BukkitServerFingerprint;
import com.g4vrk.react.bukkit.util.BukkitServerSnapshot;
import com.g4vrk.react.placeholder.registry.SimplePlaceholderRegistry;
import com.g4vrk.react.platform.ReactPlatform;
import com.g4vrk.react.platform.command.PlatformCommandBridge;
import com.g4vrk.react.platform.listener.PlatformListenerBridge;
import com.g4vrk.react.platform.reboot.PluginRebootMessage;
import com.g4vrk.react.platform.reboot.PreparedPluginReboot;
import com.g4vrk.react.platform.update.PlatformUpdateSource;
import com.g4vrk.react.player.registry.PlayerRegistry;
import com.g4vrk.schedula.task.scheduler.TaskScheduler;
import com.github.retrooper.packetevents.PacketEvents;
import net.kyori.adventure.audience.Audience;
import net.kyori.adventure.key.Key;
import org.bukkit.Bukkit;
import org.bukkit.GameMode;
import org.bukkit.Keyed;
import org.bukkit.Location;
import org.bukkit.Material;
import org.bukkit.Server;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Entity;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.bukkit.util.BoundingBox;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

/**
 * Shared {@link ReactPlatform} implementation for Bukkit-derived servers (Spigot, Paper, and Folia).
 */
public final class BukkitPlatform implements ReactPlatform {

    private static final int MAX_AIM_CACHE = 2048;
    private static final String[] MATERIAL_KEYS = buildMaterialKeys();
    private static final ThreadLocal<Location> PLAYER_LOCATION = ThreadLocal.withInitial(() -> new Location(null, 0.0D, 0.0D, 0.0D));
    private static final ThreadLocal<Location> ENTITY_LOCATION = ThreadLocal.withInitial(() -> new Location(null, 0.0D, 0.0D, 0.0D));

    private final Plugin plugin;
    private final TaskScheduler<Entity> scheduler;
    private final String platformName;
    private final String artifactPrefix;
    private final ConcurrentHashMap<UUID, CachedAimSnapshot> aimSnapshotCache = new ConcurrentHashMap<>();

    private @Nullable ReactPlaceholderExpansion placeholderExpansion;
    private @Nullable BukkitPacketCapture packetCapture;

    public BukkitPlatform(
            final @NotNull Plugin plugin,
            final @NotNull TaskScheduler<Entity> scheduler,
            final @NotNull String platformName,
            final @NotNull String artifactPrefix
    ) {

        this.plugin = plugin;
        this.scheduler = scheduler;
        this.platformName = platformName;
        this.artifactPrefix = artifactPrefix;

    }

    @Override
    public @NotNull String platformName() {

        return platformName;

    }

    @Override
    public @NotNull String pluginName() {

        return plugin.getName();

    }

    @Override
    public @NotNull String pluginVersion() {

        return plugin.getDescription().getVersion();

    }

    @Override
    public boolean enabled() {

        return plugin.isEnabled();

    }

    @Override
    public @NotNull Path dataDirectory() {

        return plugin.getDataFolder().toPath();

    }

    @Override
    public @NotNull String serverFingerprint() {

        return BukkitServerFingerprint.of(Bukkit.getServer());

    }

    @Override
    public @Nullable ServerSnapshot serverSnapshot() {

        return BukkitServerSnapshot.capture(plugin.getServer());

    }

    @Override
    public @Nullable AimSnapshot aimSnapshot(
            final @NotNull PlatformPlayer platformPlayer,
            final int targetEntityId
    ) {

        final Player player = platformPlayer.unwrap(Player.class);
        if (player == null || !player.isOnline()) {
            return null;
        }
        final Location position = PLAYER_LOCATION.get();
        final Location entityPosition = ENTITY_LOCATION.get();
        try {
            player.getLocation(position);
            final double x = position.getX();
            final double y = position.getY();
            final double z = position.getZ();
            final ItemStack item = player.getInventory().getItemInMainHand();
            final Material material = item.getType();
            final int ticksLived = player.getTicksLived();
            final UUID playerId = player.getUniqueId();
            final CachedAimSnapshot cached = aimSnapshotCache.get(playerId);
            if (cached != null && cached.matches(ticksLived, targetEntityId, x, y, z, material)) {
                return cached.snapshot();
            }
            final Collection<Entity> nearbyEntities = BukkitEntityRegion.nearbyTargetsIfOwned(player, targetEntityId);
            if (nearbyEntities == null) {
                return null;
            }
            final boolean regionized = BukkitEntityRegion.isRegionized();
            Entity target = null;
            int targetsInRange = 0;
            for (final Entity entity : nearbyEntities) {
                if (regionized && !BukkitEntityRegion.owns(entity)) {
                    continue;
                }
                if (target == null && entity.getEntityId() == targetEntityId) {
                    target = entity;
                }
                if (!(entity instanceof LivingEntity) || entity.isDead()) {
                    continue;
                }
                if (entity instanceof final Player other && other.getGameMode() == GameMode.SPECTATOR) {
                    continue;
                }
                entity.getLocation(entityPosition);
                final double dx = entityPosition.getX() - x;
                final double dy = entityPosition.getY() - y;
                final double dz = entityPosition.getZ() - z;
                if (dx * dx + dy * dy + dz * dz <= 36.0) {
                    targetsInRange++;
                }
            }
            final boolean targetValid = target != null && target.isValid() && !target.isDead()
                    && target.getWorld().equals(player.getWorld());
            final BoundingBox box = targetValid ? target.getBoundingBox() : null;
            final float ping = ping(player);
            final AimSnapshot snapshot = new AimSnapshot(
                    x,
                    y,
                    z,
                    player.getEyeHeight(),
                    targetValid,
                    box == null ? 0.0 : box.getMinX(),
                    box == null ? 0.0 : box.getMinY(),
                    box == null ? 0.0 : box.getMinZ(),
                    box == null ? 0.0 : box.getMaxX(),
                    box == null ? 0.0 : box.getMaxY(),
                    box == null ? 0.0 : box.getMaxZ(),
                    targetsInRange,
                    materialKey(material),
                    material.isEdible(),
                    material.isBlock(),
                    ping,
                    -1
            );
            if (aimSnapshotCache.size() >= MAX_AIM_CACHE) {
                aimSnapshotCache.clear();
            }
            aimSnapshotCache.put(playerId, new CachedAimSnapshot(ticksLived, targetEntityId, x, y, z, material, snapshot));
            return snapshot;
        } finally {
            position.setWorld(null);
            entityPosition.setWorld(null);
        }

    }

    private static String @NotNull [] buildMaterialKeys() {

        final Material[] materials = Material.values();
        final String[] keys = new String[materials.length];
        for (int index = 0; index < materials.length; index++) {
            keys[index] = "minecraft:" + materials[index].name().toLowerCase(Locale.ROOT);
        }
        return keys;

    }

    private static @NotNull String materialKey(final @NotNull Material material) {

        final int ordinal = material.ordinal();
        return ordinal >= 0 && ordinal < MATERIAL_KEYS.length
                ? MATERIAL_KEYS[ordinal]
                : "minecraft:" + material.name().toLowerCase(Locale.ROOT);

    }

    private record CachedAimSnapshot(
            int ticksLived,
            int targetEntityId,
            double x,
            double y,
            double z,
            @NotNull Material material,
            @NotNull AimSnapshot snapshot
    ) {

        private boolean matches(
                final int ticksLived,
                final int targetEntityId,
                final double x,
                final double y,
                final double z,
                final @NotNull Material material
        ) {

            return this.ticksLived == ticksLived
                    && this.targetEntityId == targetEntityId
                    && this.material == material
                    && Double.compare(this.x, x) == 0
                    && Double.compare(this.y, y) == 0
                    && Double.compare(this.z, z) == 0;

        }

    }

    private static float ping(final @NotNull Player player) {

        try {
            return Math.max(0.0f, PacketEvents.getAPI().getPlayerManager().getPing(player));
        } catch (final RuntimeException ignored) {
            return 0.0f;
        }

    }

    @Override
    public @NotNull Plugin pluginHandle() {

        return plugin;

    }

    @Override
    public void dispatchConsoleCommand(
            final @NotNull String command
    ) {

        plugin.getServer().dispatchCommand(plugin.getServer().getConsoleSender(), command);

    }

    @Override
    public @NotNull Audience console() {

        final Server server = plugin.getServer();
        final CommandSender console = server == null ? null : server.getConsoleSender();
        return console == null ? Audience.empty() : BukkitPlatformSender.wrap(console);

    }

    @Override
    public @NotNull PlatformPlayer adaptPlayer(final @NotNull Object nativePlayer) {

        if (!(nativePlayer instanceof final Player player)) {
            throw new IllegalArgumentException("Expected a Bukkit player");
        }
        return new BukkitPlatformPlayer(player);

    }

    @Override
    public @Nullable PlatformPlayer player(
            final @NotNull UUID uniqueId
    ) {

        final Player player = plugin.getServer().getPlayer(uniqueId);
        return player == null ? null : new BukkitPlatformPlayer(player);

    }

    @Override
    public @Nullable PlatformPlayer player(
            final @NotNull String name
    ) {

        final Player player = plugin.getServer().getPlayerExact(name);
        return player == null ? null : new BukkitPlatformPlayer(player);

    }

    @Override
    public @NotNull Collection<? extends PlatformPlayer> onlinePlayers() {

        final Collection<? extends Player> online = plugin.getServer().getOnlinePlayers();
        final List<PlatformPlayer> wrapped = new ArrayList<>(online.size());
        for (final Player player : online) {
            wrapped.add(new BukkitPlatformPlayer(player));
        }
        return wrapped;

    }

    @Override
    public @NotNull TaskScheduler<PlatformPlayer> createScheduler() {

        return scheduler.mapEntity(player -> (Entity) player.handle());

    }

    @Override
    public void disableSelf() {

        plugin.getServer().getPluginManager().disablePlugin(plugin);

    }

    @Override
    public @NotNull PlatformCommandBridge createCommands(
            final @NotNull TaskScheduler<PlatformPlayer> scheduler
    ) {

        return new BukkitCommandBridge(plugin, scheduler);

    }

    @Override
    public @NotNull PlatformListenerBridge createListeners(
            final @NotNull Logger logger
    ) {

        return new BukkitListenerBridge(plugin, logger, this::closeCapture);

    }

    @Override
    public synchronized @NotNull PacketCapture capture(
            final @NotNull RCPPlayerRegistry players,
            final @NotNull Logger logger
    ) {

        if (packetCapture == null) {
            packetCapture = new BukkitPacketCapture(scheduler, players, logger);
        }
        return packetCapture;

    }

    private synchronized void closeCapture() {

        if (packetCapture != null) {
            packetCapture.close();
            packetCapture = null;
        }

    }

    @Override
    public @NotNull Key resolveSoundKey(
            final @NotNull String soundName
    ) {

        if (soundName.indexOf(':') < 0 && soundName.indexOf('.') < 0) {
            final Keyed sound = XSound.matchXSound(soundName).map(XSound::parseSound).orElse(null);
            if (sound != null) {
                return Key.key(sound.getKey().toString());
            }
        }
        return Key.key(soundName);

    }

    @Override
    public @NotNull PlatformUpdateSource updateSource(
            final @NotNull Logger logger
    ) {

        Path jar;
        try {
            jar = PluginReboot.findJar(plugin).toPath();
        } catch (final IllegalStateException ex) {
            logger.warn("Plugin updates are off: {}", ex.getMessage());
            jar = null;
        }
        return new PlatformUpdateSource(
                jar,
                plugin.getServer().getUpdateFolderFile().toPath(),
                artifactPrefix,
                plugin.getDescription().getVersion()
        );

    }

    @Override
    public boolean isBedrockPlayer(
            final @NotNull UUID uniqueId
    ) {

        return BukkitBedrockDetector.isBedrockPlayer(uniqueId);

    }

    @Override
    public boolean asyncMessaging() {

        return true;

    }

    @Override
    public void registerPlaceholders(
            final @NotNull PlayerRegistry playerRegistry,
            final @NotNull SimplePlaceholderRegistry placeholders,
            final @NotNull Supplier<@Nullable String> rcpStatus,
            final @NotNull Logger logger
    ) {

        if (plugin.getServer().getPluginManager().getPlugin("PlaceholderAPI") == null) {
            return;
        }
        logger.info("Registering PlaceholderAPI expansion...");
        this.placeholderExpansion = new ReactPlaceholderExpansion(
                plugin.getName(),
                "g4vrk",
                plugin.getDescription().getVersion(),
                playerRegistry,
                placeholders,
                offlinePlayer -> {
                    final String status = rcpStatus.get();
                    return status == null ? "" : status;
                }
        );
        this.placeholderExpansion.register();

    }

    @Override
    public void unregisterPlaceholders(
            final @NotNull Logger logger
    ) {

        if (this.placeholderExpansion != null) {
            try {
                this.placeholderExpansion.unregister();
            } finally {
                this.placeholderExpansion = null;
            }
        }

    }

    @Override
    public @NotNull PreparedPluginReboot preparePluginReboot(
            final @NotNull PlatformSender sender,
            final @NotNull PluginRebootMessage messages
    ) {

        final CommandSender bukkitSender = sender.unwrap(CommandSender.class);
        if (bukkitSender == null) {
            throw new IllegalStateException("Unsupported command sender type");
        }
        final PluginReboot reboot = PluginReboot.prepare(plugin, bukkitSender, new PluginReboot.MessageSet(messages.unloaded(), messages.loaded(), messages.failed()));
        return new PreparedPluginReboot() {

            @Override
            public @NotNull String artifactName() {

                return reboot.jar().getName();

            }

            @Override
            public @NotNull String newVersion() {

                return reboot.newVersion();

            }

            @Override
            public void schedule() {

                /*
                 * Run outside the command dispatch: disabling React tears down this command manager.
                 */
                Bukkit.getScheduler().runTask(plugin, reboot);

            }

        };

    }

}
