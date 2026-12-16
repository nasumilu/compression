/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

import org.jspecify.annotations.NullMarked;

/**
 * JPMS binding for Brotli 1.2.1 (RFC 7932).
 *
 * <p>This module compresses a buffer or file into one finished Brotli stream and
 * decompresses one finished stream. Each {@code compress} call uses the quality,
 * sliding-window size, and mode from {@link io.nasumilu.compression.brotli.BrotliOptions}.
 * The decoder reads the window size from the stream header.
 *
 * <p>Application code enters through the compression SPI in {@code nasumilu.compression}:
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(BrotliOptions.class)
 *         .quality(6)
 *         .forText()
 *         .windowBits(22)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 *
 * try (Decompressor decompressor = Decompressor.with(BrotliDecompressOptions.class)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>A modular application resolves the service providers by requiring this module:
 * <pre>{@code
 * module com.example.app {
 *     requires nasumilu.compression;
 *     requires nasumilu.brotli.compression;
 * }
 * }</pre>
 *
 * <p>{@code @}{@link org.jspecify.annotations.NullMarked NullMarked} applies to every
 * package in this module, so reference types in the exported API are non-null unless a
 * member says otherwise. This module requires {@code org.jspecify} for that annotation
 * and {@code nasumilu.compression} for {@link io.nasumilu.compression.Compressor},
 * {@link io.nasumilu.compression.Decompressor}, and the service interfaces below.
 *
 * <p>The exported package {@code io.nasumilu.compression.brotli} contains the configuration API:
 * <ul>
 *   <li>{@link io.nasumilu.compression.brotli.BrotliOptions} configures compression.
 *       Defaults are quality {@code 6}, window bits {@code 22} (a 4 MiB LZ77 window),
 *       and {@link io.nasumilu.compression.brotli.BrotliMode#GENERIC}.
 *       Quality runs from {@code 0} through {@code 11}: {@code 1} through {@code 6} suit
 *       dynamic payloads, and {@code 9} through {@code 11} spend more CPU for a smaller
 *       result. Window bits run from {@code 10} through {@code 24} (1 KiB through 16 MiB).
 *       {@code quality} and {@code windowBits} throw {@link IllegalArgumentException}
 *       outside those ranges. {@code mode} rejects {@code null}.</li>
 *   <li>{@link io.nasumilu.compression.brotli.BrotliMode} selects the encoder mode.
 *       {@link io.nasumilu.compression.brotli.BrotliMode#GENERIC} suits mixed or binary
 *       payloads. {@link io.nasumilu.compression.brotli.BrotliMode#TEXT} suits UTF-8 text,
 *       HTML, CSS, JavaScript, and JSON, and {@code forText()} selects it.
 *       {@link io.nasumilu.compression.brotli.BrotliMode#FONT} suits WOFF 2.0 fonts, and
 *       {@code forFont()} selects it.</li>
 *   <li>{@link io.nasumilu.compression.brotli.BrotliDecompressOptions} builds a decompressor.
 *       {@code build()} is the only method. The stream header supplies the window size.</li>
 * </ul>
 *
 * <p>The module provides {@link io.nasumilu.compression.spi.CompressionProvider} with
 * {@link io.nasumilu.compression.brotli.internal.BrotliCompressionProvider}. That provider's
 * {@code optionsType()} is {@link io.nasumilu.compression.brotli.BrotliOptions
 * BrotliOptions.class} and {@code newOptions()} returns a builder at the defaults above.
 * It provides {@link io.nasumilu.compression.spi.DecompressionProvider} with
 * {@link io.nasumilu.compression.brotli.internal.BrotliDecompressionProvider}. That
 * provider's {@code optionsType()} is {@link io.nasumilu.compression.brotli.BrotliDecompressOptions
 * BrotliDecompressOptions.class} and {@code newOptions()} returns an empty builder.
 * {@code nasumilu.compression} declares {@code uses} for both services.
 * {@code Compressor.with} and {@code Decompressor.with} look the providers up by options
 * class. A resolved graph that lacks a provider for the requested class throws
 * {@link IllegalArgumentException}.
 *
 * <p>The provider classes, {@code BrotliCompressor}, {@code BrotliDecompressor}, and the
 * generated FFM bindings in {@code io.nasumilu.compression.brotli.ffm} stay inside this
 * module. The FFM package is omitted from the published Javadoc.
 *
 * <p>Each {@code compress} or {@code decompress} call creates its native state for that
 * call and releases it before returning.
 * {@link io.nasumilu.compression.Compressor#close()} and
 * {@link io.nasumilu.compression.Decompressor#close()} do no further work, and
 * try-with-resources remains the usual shape.
 * A zero-length compressed buffer decompresses to an empty result. A truncated or corrupt
 * stream throws {@link IllegalArgumentException}, including the decoder's error text when
 * Brotli reports one. A native compress failure throws {@link IllegalStateException}.
 * {@code null} arguments throw {@link NullPointerException}.
 *
 * <p>The native library {@code brotli} for Linux, macOS, and Windows ({@code x86_64} and
 * {@code aarch64}) is packed in this module and loaded on first use from
 * {@code /native/brotli}. Launch the JVM with
 * {@code --enable-native-access=nasumilu.brotli.compression}. An unsupported operating
 * system or architecture fails when the library loads, and a missing bundled library
 * fails with {@link UnsatisfiedLinkError}.
 */
@NullMarked
module nasumilu.brotli.compression {
    requires org.jspecify;
    requires transitive nasumilu.compression;
    requires java.logging;

    exports io.nasumilu.compression.brotli;

    provides io.nasumilu.compression.spi.CompressionProvider
            with io.nasumilu.compression.brotli.internal.BrotliCompressionProvider;

    provides io.nasumilu.compression.spi.DecompressionProvider
            with io.nasumilu.compression.brotli.internal.BrotliDecompressionProvider;
}
