/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

import org.jspecify.annotations.NullMarked;

/**
 * JPMS binding for LZ4 1.11.1.
 *
 * <p>This module compresses a buffer or file into one LZ4 frame and decompresses
 * one LZ4 frame. The frame uses magic number {@code 0x184D2204} and is compatible
 * with the {@code lz4} command-line tool. Each {@code compress} call writes the
 * level, checksums, block mode, and block size from
 * {@link io.nasumilu.compression.lz4.Lz4Options}, and it stores the uncompressed
 * length in the frame header when that length is greater than zero. The decoder
 * reads the block size, block mode, and checksum flags from the header.
 * A buffer whose first bytes are not that magic number fails in
 * {@code LZ4F_getFrameInfo}.
 *
 * <p>Application code enters through the compression SPI in {@code nasumilu.compression}:
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(Lz4Options.class)
 *         .level(9)
 *         .checksum(true)
 *         .blockChecksum(true)
 *         .independentBlocks(true)
 *         .blockSize(Lz4BlockSize.MAX_1MB)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 *
 * try (Decompressor decompressor = Decompressor.with(Lz4DecompressOptions.class)
 *         .skipChecksums(false)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>A modular application resolves the service providers by requiring this module:
 * <pre>{@code
 * module com.example.app {
 *     requires nasumilu.compression;
 *     requires nasumilu.lz4.compression;
 * }
 * }</pre>
 *
 * <p>{@code @}{@link org.jspecify.annotations.NullMarked NullMarked} applies to every
 * package in this module, so reference types in the exported API are non-null unless a
 * member says otherwise. This module requires {@code org.jspecify} for that annotation
 * and {@code nasumilu.compression} for {@link io.nasumilu.compression.Compressor},
 * {@link io.nasumilu.compression.Decompressor}, and the service interfaces below.
 *
 * <p>The exported package {@code io.nasumilu.compression.lz4} contains the configuration API:
 * <ul>
 *   <li>{@link io.nasumilu.compression.lz4.Lz4Options} configures compression.
 *       Defaults are level {@code 0} (fast LZ4), a content checksum, no per-block
 *       checksum, independent blocks, and
 *       {@link io.nasumilu.compression.lz4.Lz4BlockSize#DEFAULT} (64 KB).
 *       {@code level} accepts {@code 0} through {@code 12}. Levels {@code 0} and
 *       {@code 1} select fast LZ4. Level {@code 2} is the fastest LZ4HC setting,
 *       levels {@code 3} through {@code 9} trade speed for ratio, and levels
 *       {@code 10} through {@code 12} use the optimal parser.
 *       {@code level} throws {@link IllegalArgumentException} outside
 *       {@code 0} through {@code 12}. {@code blockSize} throws
 *       {@link NullPointerException} when the argument is {@code null}.</li>
 *   <li>{@link io.nasumilu.compression.lz4.Lz4BlockSize} selects the maximum
 *       uncompressed size of one frame block: 64 KB, 256 KB, 1 MB, or 4 MB.
 *       {@link io.nasumilu.compression.lz4.Lz4BlockSize#DEFAULT} is the frame
 *       default, 64 KB.</li>
 *   <li>{@link io.nasumilu.compression.lz4.Lz4DecompressOptions} configures decompression.
 *       {@code skipChecksums} defaults to {@code false}, so xxHash32 values in the
 *       frame are verified. Level, block size, and block mode come from the frame.</li>
 * </ul>
 *
 * <p>The module provides {@link io.nasumilu.compression.spi.CompressionProvider} with
 * {@link io.nasumilu.compression.lz4.internal.Lz4CompressionProvider}. That provider's
 * {@code optionsType()} is {@link io.nasumilu.compression.lz4.Lz4Options
 * Lz4Options.class} and {@code newOptions()} returns a builder at the defaults above.
 * It provides {@link io.nasumilu.compression.spi.DecompressionProvider} with
 * {@link io.nasumilu.compression.lz4.internal.Lz4DecompressionProvider}. That
 * provider's {@code optionsType()} is {@link io.nasumilu.compression.lz4.Lz4DecompressOptions
 * Lz4DecompressOptions.class} and {@code newOptions()} returns a builder that
 * verifies checksums. {@code nasumilu.compression} declares {@code uses} for both
 * services. {@code Compressor.with} and {@code Decompressor.with} look the providers
 * up by options class. A resolved graph that lacks a provider for the requested
 * class throws {@link IllegalArgumentException}.
 *
 * <p>The provider classes, {@code Lz4Compressor}, {@code Lz4Decompressor}, and the
 * generated FFM bindings in {@code io.nasumilu.compression.lz4.ffm} stay inside this
 * module. The FFM package is omitted from the published Javadoc.
 *
 * <p>Each {@code compress} call is one {@code LZ4F_compressFrame} on the calling
 * thread. The compressor keeps the settings from {@code build()} and holds no
 * native context between calls, so
 * {@link io.nasumilu.compression.Compressor#close()} returns immediately.
 * {@link io.nasumilu.compression.lz4.Lz4DecompressOptions#build()} creates one
 * {@code LZ4F} decompression context. Each {@code decompress} call reads one frame
 * through that context, and
 * {@link io.nasumilu.compression.Decompressor#close()} frees it. A later
 * {@code decompress} throws {@link IllegalStateException}. A zero-length compressed
 * buffer decompresses to an empty result. An {@code LZ4F} error, including a failed
 * checksum or a buffer that is not an LZ4 frame, throws
 * {@link IllegalArgumentException} and includes the name from
 * {@code LZ4F_getErrorName}. When the frame header stores a content size and the
 * frame is truncated, {@code decompress} throws {@link IllegalArgumentException}.
 * {@code null} arguments throw {@link NullPointerException}.
 *
 * <p>The native library {@code lz4} for Linux, macOS, and Windows ({@code x86_64} and
 * {@code aarch64}) is packed in this module and loaded on first use from
 * {@code /native/lz4}. Launch the JVM with
 * {@code --enable-native-access=nasumilu.lz4.compression}. An unsupported operating
 * system or architecture fails when the library loads, and a missing bundled library
 * fails with {@link UnsatisfiedLinkError}.
 */
@NullMarked
module nasumilu.lz4.compression {
    requires org.jspecify;
    requires transitive nasumilu.compression;
    requires java.logging;

    exports io.nasumilu.compression.lz4;

    provides io.nasumilu.compression.spi.CompressionProvider
            with io.nasumilu.compression.lz4.internal.Lz4CompressionProvider;

    provides io.nasumilu.compression.spi.DecompressionProvider
            with io.nasumilu.compression.lz4.internal.Lz4DecompressionProvider;
}
