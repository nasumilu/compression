/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

import org.jspecify.annotations.NullMarked;

/**
 * JPMS binding for Snappy 1.3.1.
 *
 * <p>This module compresses a buffer or file into one raw Snappy block and
 * decompresses one raw Snappy block. The block starts with the uncompressed
 * length, stored as a little-endian varint of one to five bytes, and continues
 * with literals and backreferences. The block carries no checksum. Each
 * {@code compress} call uses Snappy compression level {@code 1}, the library
 * default, from {@link io.nasumilu.compression.snappy.SnappyOptions}. The
 * bundled encoder searches for matches inside 64 KiB blocks. The decompressor
 * reads the length from the preamble.
 *
 * <p>The optional Snappy framing format is a different layout. Its first chunk
 * is a stream identifier, and its data chunks carry checksums. A buffer in
 * that layout fails decompression.
 *
 * <p>Application code enters through the compression SPI in {@code nasumilu.compression}:
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(SnappyOptions.class)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 *
 * try (Decompressor decompressor = Decompressor.with(SnappyDecompressOptions.class)
 *         .validateBuffer(true)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>A modular application resolves the service providers by requiring this module:
 * <pre>{@code
 * module com.example.app {
 *     requires nasumilu.compression;
 *     requires nasumilu.snappy.compression;
 * }
 * }</pre>
 *
 * <p>{@code @}{@link org.jspecify.annotations.NullMarked NullMarked} applies to every
 * package in this module, so reference types in the exported API are non-null unless a
 * member says otherwise. This module requires {@code org.jspecify} for that annotation
 * and {@code nasumilu.compression} for {@link io.nasumilu.compression.Compressor},
 * {@link io.nasumilu.compression.Decompressor}, and the service interfaces below.
 *
 * <p>The exported package {@code io.nasumilu.compression.snappy} contains the configuration API:
 * <ul>
 *   <li>{@link io.nasumilu.compression.snappy.SnappyOptions} builds a compressor.
 *       {@code build()} is the only method. The encoder runs at level {@code 1}
 *       and matches inside 64 KiB blocks. An uncompressed length above
 *       {@code 4294967295} bytes ({@code 2^32 - 1}) cannot be stored in the
 *       preamble, and {@code compress} then throws {@link IllegalStateException}.
 *       A native compress failure throws {@link IllegalStateException} and includes
 *       the Snappy status code.</li>
 *   <li>{@link io.nasumilu.compression.snappy.SnappyDecompressOptions} builds a decompressor.
 *       {@code validateBuffer} defaults to {@code true}, so
 *       {@code snappy_validate_compressed_buffer} scans the block before the output
 *       is allocated. {@code validateBuffer(false)} reads the preamble length and
 *       allocates that many bytes before decoding the body. A block that cannot be
 *       decoded throws {@link IllegalArgumentException} and includes the Snappy
 *       status code.</li>
 * </ul>
 *
 * <p>The module provides {@link io.nasumilu.compression.spi.CompressionProvider} with
 * {@link io.nasumilu.compression.snappy.internal.SnappyCompressionProvider}. That provider's
 * {@code optionsType()} is {@link io.nasumilu.compression.snappy.SnappyOptions
 * SnappyOptions.class} and {@code newOptions()} returns a builder.
 * It provides {@link io.nasumilu.compression.spi.DecompressionProvider} with
 * {@link io.nasumilu.compression.snappy.internal.SnappyDecompressionProvider}. That
 * provider's {@code optionsType()} is {@link io.nasumilu.compression.snappy.SnappyDecompressOptions
 * SnappyDecompressOptions.class} and {@code newOptions()} returns a builder that
 * validates the block before allocating the output.
 * {@code nasumilu.compression} declares {@code uses} for both services.
 * {@code Compressor.with} and {@code Decompressor.with} look the providers up by options
 * class. A resolved graph that lacks a provider for the requested class throws
 * {@link IllegalArgumentException}.
 *
 * <p>The provider classes, {@code SnappyCompressor}, {@code SnappyDecompressor}, and the
 * generated FFM bindings in {@code io.nasumilu.compression.snappy.ffm} stay inside this
 * module. The FFM package is omitted from the published Javadoc.
 *
 * <p>Each {@code compress} or {@code decompress} call allocates its scratch in a confined
 * arena and releases that arena before returning. The compressor and the decompressor
 * keep no native context between calls.
 * {@link io.nasumilu.compression.Compressor#close()} and
 * {@link io.nasumilu.compression.Decompressor#close()} do no further work, and
 * try-with-resources remains the usual shape.
 * Compressing a zero-length input writes a one-byte block whose value is the varint
 * {@code 0}. A zero-length compressed buffer decompresses to an empty result.
 * {@code null} arguments throw {@link NullPointerException}.
 *
 * <p>The native library {@code snappy} for Linux, macOS, and Windows ({@code x86_64} and
 * {@code aarch64}) is packed in this module and loaded on first use from
 * {@code /native/snappy}. Launch the JVM with
 * {@code --enable-native-access=nasumilu.snappy.compression}. An unsupported operating
 * system or architecture fails when the library loads, and a missing bundled library
 * fails with {@link UnsatisfiedLinkError}.
 */
@NullMarked
module nasumilu.snappy.compression {
    requires org.jspecify;
    requires transitive nasumilu.compression;
    requires java.logging;

    exports io.nasumilu.compression.snappy;

    provides io.nasumilu.compression.spi.CompressionProvider
            with io.nasumilu.compression.snappy.internal.SnappyCompressionProvider;

    provides io.nasumilu.compression.spi.DecompressionProvider
            with io.nasumilu.compression.snappy.internal.SnappyDecompressionProvider;
}
