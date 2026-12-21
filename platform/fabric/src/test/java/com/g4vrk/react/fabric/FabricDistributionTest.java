package com.g4vrk.react.fabric;

import org.jetbrains.annotations.NotNull;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * Checks that the Fabric metadata points at a packaged entry point and at the nested jars the build bundles.
 */
final class FabricDistributionTest {

    @Test
    void metadataDeclaresAServerEntryPointThatIsPackaged() throws IOException {

        final String metadata = metadata();
        assertTrue(metadata.contains("\"environment\": \"server\""));
        assertTrue(metadata.contains("\"main\": [\"com.g4vrk.react.fabric.FabricPlugin\"]"));
        assertNotNull(getClass().getResource("/com/g4vrk/react/fabric/FabricPlugin.class"));
        assertFalse(metadata.contains("${"), "fabric.mod.json placeholders must be expanded");

    }

    @Test
    void nestedAdventurePlatformJarMatchesTheBundledVersion() throws IOException {

        final String version = System.getProperty("react.fabric.adventurePlatform");
        assertNotNull(version, "the build must pass the bundled adventure-platform-fabric version");
        assertTrue(
                metadata().contains("\"file\": \"META-INF/jars/adventure-platform-fabric-" + version + ".jar\""),
                "fabric.mod.json must reference the adventure-platform-fabric jar the shadow jar bundles"
        );

    }

    private @NotNull String metadata() throws IOException {

        try (InputStream stream = getClass().getResourceAsStream("/fabric.mod.json")) {
            assertNotNull(stream, "fabric.mod.json must be packaged in the Fabric distribution");
            return new String(stream.readAllBytes(), StandardCharsets.UTF_8);
        }

    }

}
