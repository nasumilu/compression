/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.spi;

import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Consumer;

/**
 * Extracts a native library bundled in a codec module and loads it once.
 *
 * <p>Codec modules call {@link #load} on first use. This module's gzip and zlib
 * engines do not call it. They use {@link java.util.zip.Deflater} and
 * {@link java.util.zip.Inflater}. The {@code loader} argument is the codec
 * module's {@code System::load} method reference, so the restricted call is
 * attributed to that module. The JVM still needs
 * {@code --enable-native-access} for the codec module that invokes {@code System.load}.
 *
 * <p>The resource path is {@code basePath + "/" + os + "-" + arch + "/" + fileName}.
 * {@code basePath} has no trailing slash, for example {@code /native/zstd}.
 * {@code libraryName} is the base name without a {@code lib} prefix or an
 * extension, for example {@code zstd}. The operating system comes from
 * {@code os.name}: a name containing {@code win} selects {@code windows}, a name
 * containing {@code mac} or {@code darwin} selects {@code macos}, and a name
 * containing {@code nux} or {@code nix} selects {@code linux}. The architecture
 * comes from {@code os.arch}: {@code amd64} and {@code x86_64} select
 * {@code x86_64}, and {@code aarch64} and {@code arm64} select {@code aarch64}.
 * The file name is {@code libraryName + ".dll"} on Windows,
 * {@code "lib" + libraryName + ".dylib"} on macOS, and
 * {@code "lib" + libraryName + ".so"} on Linux.
 *
 * <p>The bytes are copied to a temporary file. The file prefix is
 * {@code libraryName + "-ffm-"} and the suffix is {@code "-" + fileName}. A
 * shutdown hook named {@code libraryName + "-native-cleanup"} deletes that file
 * when the JVM exits. A failure to delete the file is ignored.
 *
 * <p>The pair {@code basePath + "/" + libraryName} is recorded when the call
 * starts. A later call for that pair returns without loading. A second call can
 * return while the first call is still copying the file or still inside
 * {@code loader}. A missing resource, or an {@link java.io.IOException} while
 * copying, removes the record before throwing, so a later call can try again.
 * An unsupported operating system or architecture, and an exception thrown by
 * {@code loader}, leave the record in place. A later call for that pair then
 * returns without loading.
 *
 * @see ProviderRegistry
 */
public final class NativeLibraryLoader {
    private static final Set<String> LOADED = ConcurrentHashMap.newKeySet();

    private NativeLibraryLoader() {
    }

    /**
     * Extracts {@code libraryName} from {@code ownerClass}'s module and passes the
     * extracted file to {@code loader}.
     *
     * <p>The resource is read with {@link Class#getResourceAsStream(String)}. See the
     * class description for the path layout, the platforms, and the once-per-library
     * record.
     *
     * @param ownerClass a class in the JPMS module that contains the native resource
     * @param basePath resource prefix without a trailing slash, for example
     *                 {@code /native/blosc}
     * @param libraryName base library name without a {@code lib} prefix or an
     *                    extension, for example {@code blosc} or {@code zstd}
     * @param loader called with the absolute path of the extracted file. Codec
     *               modules pass {@code System::load} so the restricted call is
     *               attributed to the calling module.
     * @throws NullPointerException if any argument is {@code null}
     * @throws UnsatisfiedLinkError if the resource is missing. The message is
     *         {@code Bundled native library not found at } followed by the
     *         resource path. The load record is removed.
     * @throws ExceptionInInitializerError if copying the resource throws
     *         {@link java.io.IOException}. The cause is that exception. The load
     *         record is removed.
     * @throws UnsupportedOperationException if {@code os.name} or {@code os.arch}
     *         is not one of the platforms listed on this class. The message starts
     *         with {@code Unsupported OS: } or {@code Unsupported architecture: }.
     *         The load record stays in place.
     */
    public static void load(Class<?> ownerClass, String basePath, String libraryName, Consumer<String> loader) {
        String key = basePath + "/" + libraryName;
        if (!LOADED.add(key)) {
            return; // Already loaded
        }

        try {
            String os = normalizeOs(System.getProperty("os.name", ""));
            String arch = normalizeArch(System.getProperty("os.arch", ""));
            String fileName = switch (os) {
                case "windows" -> libraryName + ".dll";
                case "macos" -> "lib" + libraryName + ".dylib";
                default -> "lib" + libraryName + ".so";
            };

            String resourcePath = basePath + "/" + os + "-" + arch + "/" + fileName;
            try (InputStream in = ownerClass.getResourceAsStream(resourcePath)) {
                if (in == null) {
                    LOADED.remove(key);
                    throw new UnsatisfiedLinkError("Bundled native library not found at " + resourcePath);
                }

                Path tempFile = Files.createTempFile(libraryName + "-ffm-", "-" + fileName);
                Files.copy(in, tempFile, StandardCopyOption.REPLACE_EXISTING);

                Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                    try {
                        Files.deleteIfExists(tempFile);
                    } catch (IOException ignored) {}
                }, libraryName + "-native-cleanup"));

                loader.accept(tempFile.toAbsolutePath().toString());
            }
        } catch (IOException e) {
            LOADED.remove(key);
            throw new ExceptionInInitializerError(e);
        }
    }

    private static String normalizeOs(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.contains("win")) return "windows";
        if (lower.contains("mac") || lower.contains("darwin")) return "macos";
        if (lower.contains("nux") || lower.contains("nix")) return "linux";
        throw new UnsupportedOperationException("Unsupported OS: " + raw);
    }

    private static String normalizeArch(String raw) {
        String lower = raw.toLowerCase(Locale.ROOT);
        if (lower.equals("amd64") || lower.equals("x86_64")) return "x86_64";
        if (lower.equals("aarch64") || lower.equals("arm64")) return "aarch64";
        throw new UnsupportedOperationException("Unsupported architecture: " + raw);
    }
}
