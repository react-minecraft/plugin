package com.g4vrk.react.origin;

import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Objects;
import java.util.regex.Pattern;

/**
 * Resolves and caches the opaque distribution origin token bundled with a React artifact.
 *
 * <p>Once a valid token is persisted in {@code .origin} inside the plugin data directory,
 * subsequent plugin updates preserve that initial value even if the replacement artifact omits or
 * changes its bundled resource.</p>
 */
public final class DistributionOrigin {

    private static final String RESOURCE_PATH = "/META-INF/react.origin";
    private static final String CACHE_FILE = ".origin";
    private static final int MAX_BYTES = 512;
    private static final Pattern TOKEN_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{16,256}$");

    private DistributionOrigin() {

    }

    /**
     * Resolves the distribution origin token from the given anchor class loaders or the local
     * {@code .origin} cache file inside {@code dataDirectory}.
     *
     * @param dataDirectory the plugin data directory
     * @param anchors       candidate classes whose resources may contain the bundled token
     * @return the validated token, or {@code null} when absent, invalid, or unreadable
     */
    public static @Nullable String resolve(
            final @NotNull Path dataDirectory,
            final @NotNull Class<?>... anchors
    ) {

        Objects.requireNonNull(dataDirectory, "dataDirectory");

        final String bundledToken = readFromAnchors(anchors);
        final Path cacheFile = dataDirectory.resolve(CACHE_FILE);
        final String cachedToken = readFromFile(cacheFile);

        if (bundledToken != null) {
            if (cachedToken != null) {
                return cachedToken;
            }
            writeAtomically(dataDirectory, cacheFile, bundledToken);
            return bundledToken;
        }
        return cachedToken;

    }

    private static @Nullable String readFromAnchors(
            final @NotNull Class<?>... anchors
    ) {

        if (anchors == null) {
            return null;
        }
        for (final Class<?> anchor : anchors) {
            if (anchor == null) {
                continue;
            }
            try (final InputStream stream = anchor.getResourceAsStream(RESOURCE_PATH)) {
                if (stream != null) {
                    return readAndValidate(stream);
                }
            } catch (final IOException ignored) {
                /*
                 * Unreadable origin resources must never fail plugin startup.
                 */
            }
        }
        return null;

    }

    private static @Nullable String readFromFile(
            final @NotNull Path file
    ) {

        try {
            if (!Files.isRegularFile(file)) {
                return null;
            }
            try (final InputStream stream = Files.newInputStream(file)) {
                return readAndValidate(stream);
            }
        } catch (final IOException ignored) {
            /*
             * Unreadable cache files are ignored and treated as absent.
             */
            return null;
        }

    }

    private static @Nullable String readAndValidate(
            final @NotNull InputStream stream
    ) throws IOException {

        final byte[] bytes = stream.readNBytes(MAX_BYTES + 1);
        if (bytes.length > MAX_BYTES) {
            return null;
        }
        for (final byte b : bytes) {
            if (b < 0 || (b < 0x20 && b != '\t' && b != '\n' && b != '\r') || b == 0x7F) {
                return null;
            }
        }
        final String candidate = new String(bytes, StandardCharsets.US_ASCII).strip();
        return TOKEN_PATTERN.matcher(candidate).matches() ? candidate : null;

    }

    private static void writeAtomically(
            final @NotNull Path dataDirectory,
            final @NotNull Path cacheFile,
            final @NotNull String token
    ) {

        Path tempFile = null;
        try {
            Files.createDirectories(dataDirectory);
            tempFile = Files.createTempFile(dataDirectory, ".origin-", ".tmp");
            Files.writeString(tempFile, token, StandardCharsets.UTF_8);
            try {
                Files.move(tempFile, cacheFile, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (final AtomicMoveNotSupportedException ignored) {
                Files.move(tempFile, cacheFile, StandardCopyOption.REPLACE_EXISTING);
            }
        } catch (final IOException ignored) {
            /*
             * Cache write failures must not interrupt plugin startup or log token data.
             */
        } finally {
            if (tempFile != null) {
                try {
                    Files.deleteIfExists(tempFile);
                } catch (final IOException ignored) {
                    /*
                     * Best-effort temp cleanup.
                     */
                }
            }
        }

    }

}
