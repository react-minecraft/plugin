package com.g4vrk.react.folia;

import com.g4vrk.react.bukkit.BukkitPlugin;
import org.bukkit.plugin.java.JavaPlugin;
import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks the Folia entry point and the reflective runtime contract used by the library loader.
 */
final class FoliaDistributionTest {

    private static final String RUNTIME_CLASS = "com.g4vrk.react.folia.FoliaRuntime";

    @Test
    void descriptorTargetsFoliaPluginAndDeclaresFoliaSupport() throws IOException {

        assertTrue(BukkitPlugin.class.isAssignableFrom(FoliaPlugin.class));

        final String descriptor = resource("/plugin.yml", StandardCharsets.UTF_8);
        assertTrue(descriptor.contains("main: com.g4vrk.react.folia.FoliaPlugin"));
        assertTrue(descriptor.contains("folia-supported: true"));
        assertFalse(descriptor.contains("${"), "plugin.yml placeholders must be expanded");

    }

    @Test
    void entryPointNamesARuntimeTheLoaderCanInitialize() throws Exception {

        final String entryPoint = resource("/com/g4vrk/react/folia/FoliaPlugin.class", StandardCharsets.ISO_8859_1);
        assertTrue(entryPoint.contains(RUNTIME_CLASS), "FoliaPlugin must hand the loader the Folia runtime class");

        final Class<?> runtime = Class.forName(RUNTIME_CLASS, false, getClass().getClassLoader());
        final Method initialize = runtime.getMethod("initialize", JavaPlugin.class);
        assertTrue(Modifier.isStatic(initialize.getModifiers()));
        assertEquals(Runnable[].class, initialize.getReturnType());

    }

    private @NotNull String resource(
            final @NotNull String path,
            final @NotNull Charset charset
    ) throws IOException {

        try (InputStream stream = getClass().getResourceAsStream(path)) {
            assertNotNull(stream, path + " must be packaged in the Folia distribution");
            return new String(stream.readAllBytes(), charset);
        }

    }

}
