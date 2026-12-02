package com.g4vrk.react.origin;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

/**
 * Verifies resource resolution, first-touch caching, validation bounds, and failure safety in
 * {@link DistributionOrigin}.
 */
final class DistributionOriginTest {

    @Test
    void resolvesAndCachesTrimmedTokenFromResourceAnchor(
            final @TempDir Path dataDirectory
    ) throws Exception {

        final Class<?> anchor = anchorWithResource("  origin_token_0123456789.v1-abc \r\n".getBytes(StandardCharsets.US_ASCII));

        final String resolved = DistributionOrigin.resolve(dataDirectory, anchor);

        assertEquals("origin_token_0123456789.v1-abc", resolved);
        assertEquals(
                "origin_token_0123456789.v1-abc",
                Files.readString(dataDirectory.resolve(".origin"), StandardCharsets.UTF_8)
        );

    }

    @Test
    void fallsBackAcrossAnchorsAndSurvivesMissingResourceAfterCaching(
            final @TempDir Path dataDirectory
    ) throws Exception {

        final Class<?> emptyAnchor = anchorWithResource(null);
        final Class<?> validAnchor = anchorWithResource("first_touch_origin_token_1234".getBytes(StandardCharsets.US_ASCII));

        assertEquals(
                "first_touch_origin_token_1234",
                DistributionOrigin.resolve(dataDirectory, emptyAnchor, validAnchor)
        );
        assertEquals(
                "first_touch_origin_token_1234",
                DistributionOrigin.resolve(dataDirectory, emptyAnchor)
        );

    }

    @Test
    void preservesFirstTouchCacheEvenWhenJarTokenChanges(
            final @TempDir Path dataDirectory
    ) throws Exception {

        final Class<?> initialAnchor = anchorWithResource("first_touch_origin_token_1234".getBytes(StandardCharsets.US_ASCII));
        final Class<?> updatedAnchor = anchorWithResource("second_jar_origin_token_5678".getBytes(StandardCharsets.US_ASCII));

        assertEquals("first_touch_origin_token_1234", DistributionOrigin.resolve(dataDirectory, initialAnchor));
        assertEquals("first_touch_origin_token_1234", DistributionOrigin.resolve(dataDirectory, updatedAnchor));
        assertEquals(
                "first_touch_origin_token_1234",
                Files.readString(dataDirectory.resolve(".origin"), StandardCharsets.UTF_8)
        );

    }

    @Test
    void overwritesInvalidCacheWhenValidJarResourceExists(
            final @TempDir Path dataDirectory
    ) throws Exception {

        Files.writeString(dataDirectory.resolve(".origin"), "bad", StandardCharsets.UTF_8);
        final Class<?> validAnchor = anchorWithResource("valid_origin_token_123456".getBytes(StandardCharsets.US_ASCII));

        assertEquals("valid_origin_token_123456", DistributionOrigin.resolve(dataDirectory, validAnchor));
        assertEquals(
                "valid_origin_token_123456",
                Files.readString(dataDirectory.resolve(".origin"), StandardCharsets.UTF_8)
        );

    }

    @Test
    void rejectsInvalidLengthsCharactersAndOversizedPayloads(
            final @TempDir Path tempDir
    ) throws Exception {

        final String minValid = "a".repeat(16);
        final String maxValid = "Z".repeat(256);
        assertEquals(minValid, DistributionOrigin.resolve(tempDir.resolve("min"), anchorWithResource(minValid.getBytes(StandardCharsets.US_ASCII))));
        assertEquals(maxValid, DistributionOrigin.resolve(tempDir.resolve("max"), anchorWithResource(maxValid.getBytes(StandardCharsets.US_ASCII))));

        final String padded512 = "a".repeat(32) + " ".repeat(480);
        assertEquals("a".repeat(32), DistributionOrigin.resolve(tempDir.resolve("pad512"), anchorWithResource(padded512.getBytes(StandardCharsets.US_ASCII))));

        final byte[][] invalidPayloads = new byte[][]{
                "".getBytes(StandardCharsets.US_ASCII),
                "   \n\t ".getBytes(StandardCharsets.US_ASCII),
                "a".repeat(15).getBytes(StandardCharsets.US_ASCII),
                "a".repeat(257).getBytes(StandardCharsets.US_ASCII),
                "token/with/slashes_123".getBytes(StandardCharsets.US_ASCII),
                "token with spaces 123".getBytes(StandardCharsets.US_ASCII),
                "token+invalid=123456".getBytes(StandardCharsets.US_ASCII),
                "токен_не_ascii_123456".getBytes(StandardCharsets.UTF_8),
                "valid_token_123456\0".getBytes(StandardCharsets.US_ASCII),
                "valid_token_123456\u001C".getBytes(StandardCharsets.US_ASCII),
                "\u001Bvalid_token_123456".getBytes(StandardCharsets.US_ASCII),
                "valid_token_123456\u007F".getBytes(StandardCharsets.US_ASCII),
                "a".repeat(513).getBytes(StandardCharsets.US_ASCII),
                ("a".repeat(20) + " ".repeat(500)).getBytes(StandardCharsets.US_ASCII)
        };

        for (int i = 0; i < invalidPayloads.length; i++) {
            final Path dir = tempDir.resolve("invalid-" + i);
            assertNull(DistributionOrigin.resolve(dir, anchorWithResource(invalidPayloads[i])));
            assertFalse(Files.exists(dir.resolve(".origin")));

            Files.createDirectories(dir);
            Files.write(dir.resolve(".origin"), invalidPayloads[i]);
            assertNull(DistributionOrigin.resolve(dir, anchorWithResource(null)));
        }

    }

    @Test
    void doesNotThrowOnIoFailures(
            final @TempDir Path tempDir
    ) throws Exception {

        final Path fileAsDirectory = tempDir.resolve("not-a-directory");
        Files.writeString(fileAsDirectory, "occupied", StandardCharsets.UTF_8);
        final Class<?> validAnchor = anchorWithResource("valid_origin_token_123456".getBytes(StandardCharsets.US_ASCII));
        assertEquals("valid_origin_token_123456", DistributionOrigin.resolve(fileAsDirectory, validAnchor));

        final Path dirWithDirectoryCache = tempDir.resolve("dir-cache");
        Files.createDirectories(dirWithDirectoryCache.resolve(".origin"));
        assertNull(DistributionOrigin.resolve(dirWithDirectoryCache, anchorWithResource(null)));
        assertEquals("valid_origin_token_123456", DistributionOrigin.resolve(dirWithDirectoryCache, validAnchor));

        final Class<?> failingAnchor = anchorWithFailingStream();
        final Path fallbackDir = tempDir.resolve("io-fallback");
        assertEquals("valid_origin_token_123456", DistributionOrigin.resolve(fallbackDir, failingAnchor, validAnchor));

    }

    private static @NotNull Class<?> anchorWithFailingStream() throws Exception {

        final String binaryName = StubAnchor.class.getName();
        final String resourceName = binaryName.replace('.', '/') + ".class";
        final byte[] classBytes;
        try (InputStream in = StubAnchor.class.getClassLoader().getResourceAsStream(resourceName)) {
            if (in == null) {
                throw new IllegalStateException("Missing StubAnchor class bytes");
            }
            classBytes = in.readAllBytes();
        }
        final ClassLoader loader = new ClassLoader(StubAnchor.class.getClassLoader()) {

            @Override
            protected Class<?> loadClass(
                    final String name,
                    final boolean resolve
            ) throws ClassNotFoundException {

                if (name.equals(binaryName)) {
                    final Class<?> defined = defineClass(name, classBytes, 0, classBytes.length);
                    if (resolve) {
                        resolveClass(defined);
                    }
                    return defined;
                }
                return super.loadClass(name, resolve);

            }

            @Override
            public @NotNull InputStream getResourceAsStream(
                    final String name
            ) {

                if ("META-INF/react.origin".equals(name)) {
                    return new InputStream() {

                        @Override
                        public int read() throws IOException {

                            throw new IOException("simulated read failure");

                        }

                    };
                }
                return super.getResourceAsStream(name);

            }

        };
        return Class.forName(binaryName, false, loader);

    }

    private static @NotNull Class<?> anchorWithResource(
            final byte @Nullable [] originBytes
    ) throws Exception {

        final String binaryName = StubAnchor.class.getName();
        final String resourceName = binaryName.replace('.', '/') + ".class";
        final byte[] classBytes;
        try (InputStream in = StubAnchor.class.getClassLoader().getResourceAsStream(resourceName)) {
            if (in == null) {
                throw new IllegalStateException("Missing StubAnchor class bytes");
            }
            classBytes = in.readAllBytes();
        }
        final ClassLoader loader = new ClassLoader(StubAnchor.class.getClassLoader()) {

            @Override
            protected Class<?> loadClass(
                    final String name,
                    final boolean resolve
            ) throws ClassNotFoundException {

                if (name.equals(binaryName)) {
                    final Class<?> defined = defineClass(name, classBytes, 0, classBytes.length);
                    if (resolve) {
                        resolveClass(defined);
                    }
                    return defined;
                }
                return super.loadClass(name, resolve);

            }

            @Override
            public @Nullable InputStream getResourceAsStream(
                    final String name
            ) {

                if ("META-INF/react.origin".equals(name)) {
                    return originBytes == null ? null : new ByteArrayInputStream(originBytes);
                }
                return super.getResourceAsStream(name);

            }

        };
        return Class.forName(binaryName, false, loader);

    }

    private static final class StubAnchor {

        private StubAnchor() {

        }

    }

}
