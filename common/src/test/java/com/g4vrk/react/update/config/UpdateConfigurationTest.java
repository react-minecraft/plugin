package com.g4vrk.react.update.config;

import com.g4vrk.react.extension.descriptor.ExtensionKind;
import com.g4vrk.react.update.UpdateChannel;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.slf4j.helpers.NOPLogger;

import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;

/**
 * Verifies update channels selected for fresh component configuration files.
 */
final class UpdateConfigurationTest {

    @Test
    void firstDownloadFollowsOfficialAddonSettingsAndLeavesOtherRepositoriesOnStable(
            @TempDir final Path directory
    ) throws Exception {

        final Path updates = directory.resolve("update");
        final UpdateConfiguration configuration = new UpdateConfiguration(directory, updates, "ru", NOPLogger.NOP_LOGGER);
        assertEquals(UpdateChannel.PRERELEASE, configuration.initialAddon("react-minecraft/punish-addon").effectiveChannel());
        assertEquals(UpdateChannel.PRERELEASE, configuration.initialAddon("react-minecraft/menu-addon").effectiveChannel());
        assertEquals(UpdateChannel.RELEASE, configuration.initialAddon("custom/menu-addon").effectiveChannel());
        java.nio.file.Files.writeString(updates.resolve("addons/punish-addon.yml"),
                "enabled: true\nchannel: release\npinned-version: '2.0.0'\nconfig-version: 1\n");
        final ComponentUpdateConfig pinned = configuration.initialAddon("react-minecraft/punish-addon");
        assertEquals(UpdateChannel.RELEASE, pinned.effectiveChannel());
        assertEquals("2.0.0", pinned.pinned());

    }

    @Test
    void usesStableForPluginAndNightlyForExtensions(@TempDir final Path directory) {

        final UpdateConfiguration configuration = new UpdateConfiguration(
                directory,
                directory.resolve("update"),
                "en",
                NOPLogger.NOP_LOGGER
        );

        assertEquals(UpdateChannel.RELEASE, configuration.component(null, "React").effectiveChannel());
        assertEquals(UpdateChannel.PRERELEASE,
                configuration.component(ExtensionKind.ADDON, "Hologram").effectiveChannel());
        assertEquals(UpdateChannel.PRERELEASE,
                configuration.component(ExtensionKind.RCP, "React").effectiveChannel());

    }

}
