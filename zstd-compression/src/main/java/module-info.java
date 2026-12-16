/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

import org.jspecify.annotations.NullMarked;

/**
 * JPMS binding for Zstandard 1.6.0.
 *
 * <p>This module compresses a buffer or file into one finished Zstandard frame and
 * decompresses one finished frame. Each {@code compress} call uses the level, checksum
 * flag, worker count, long-distance matching switch, and window log from
 * {@link io.nasumilu.compression.zstd.ZstdOptions}. {@code ZSTD_compress2} knows the
 * input length, and the content-size flag stays enabled, so the frame header stores
 * the uncompressed size. {@code decompress} reads that size from the header and
 * allocates the output before decoding.
 *
 * <p>Application code enters through the compression SPI in {@code nasumilu.compression}:
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(ZstdOptions.class)
 *         .level(6)
 *         .checksum(true)
 *         .workers(4)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 *
 * try (Decompressor decompressor = Decompressor.with(ZstdDecompressOptions.class)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>A modular application resolves the service providers by requiring this module:
 * <pre>{@code
 * module com.example.app {
 *     requires nasumilu.compression;
 *     requires nasumilu.zstd.compression;
 * }
 * }</pre>
 *
 * <p>{@code @}{@link org.jspecify.annotations.NullMarked NullMarked} applies to every
 * package in this module, so reference types in the exported API are non-null unless a
 * member says otherwise. This module requires {@code org.jspecify} for that annotation
 * and {@code nasumilu.compression} for {@link io.nasumilu.compression.Compressor},
 * {@link io.nasumilu.compression.Decompressor}, and the service interfaces below.
 *
 * <p>The exported package {@code io.nasumilu.compression.zstd} contains the configuration API:
 * <ul>
 *   <li>{@link io.nasumilu.compression.zstd.ZstdOptions} configures compression.
 *       Defaults are level {@code 3}, checksum off, {@code 0} workers, long distance
 *       matching left on automatic, and window log {@code 0} (chosen from the level
 *       and the input size). {@code build()} accepts the level range reported by the
 *       loaded library. The bundled 1.6.0 library reports {@code -131072} through
 *       {@code 22}. Level {@code 0} selects Zstandard's default, which is level
 *       {@code 3}. Negative levels compress faster and produce a weaker ratio.
 *       Levels {@code 20} through {@code 22} are the ultra levels and reserve more
 *       memory. {@code workers} rejects a negative count. The bundled library clamps
 *       a count above {@code 256} to {@code 256}, and an input of {@code 512} KiB or
 *       smaller stays on the calling thread. {@code windowLog} accepts {@code 0} or
 *       {@code 10} through {@code 31}. {@code longDistanceMatching(true)} forces long
 *       distance matching and, when {@code windowLog} is still {@code 0}, starts the
 *       window at {@code 128} MiB (window log {@code 27}). {@code false} leaves the
 *       native switch on automatic, which enables long distance matching for level
 *       {@code 16} and above when the window log chosen for that input is at least
 *       {@code 27}.</li>
 *   <li>{@link io.nasumilu.compression.zstd.ZstdDecompressOptions} configures decompression.
 *       The only setting is {@code maxWindowLog}, which defaults to {@code 0} and leaves
 *       the context at Zstandard's default maximum, window log {@code 27} ({@code 128} MiB).
 *       Any other value must be from {@code 10} through {@code 31}. The value is stored
 *       as {@code ZSTD_d_windowLogMax}. Zstandard applies that cap when a streaming
 *       decoder allocates its internal window buffer. {@code decompress} calls
 *       {@code ZSTD_decompressDCtx}, which writes into the output buffer supplied for
 *       that call. The frame's own window still has to be at most window log {@code 31}
 *       on the shipped 64-bit libraries.</li>
 * </ul>
 *
 * <p>The module provides {@link io.nasumilu.compression.spi.CompressionProvider} with
 * {@link io.nasumilu.compression.zstd.internal.ZstdCompressionProvider}. That provider's
 * {@code optionsType()} is {@link io.nasumilu.compression.zstd.ZstdOptions
 * ZstdOptions.class} and {@code newOptions()} returns a builder at the defaults above.
 * It provides {@link io.nasumilu.compression.spi.DecompressionProvider} with
 * {@link io.nasumilu.compression.zstd.internal.ZstdDecompressionProvider}. That
 * provider's {@code optionsType()} is {@link io.nasumilu.compression.zstd.ZstdDecompressOptions
 * ZstdDecompressOptions.class} and {@code newOptions()} returns a builder whose
 * {@code maxWindowLog} is {@code 0}.
 * {@code nasumilu.compression} declares {@code uses} for both services.
 * {@code Compressor.with} and {@code Decompressor.with} look the providers up by options
 * class. A resolved graph that lacks a provider for the requested class throws
 * {@link IllegalArgumentException}.
 *
 * <p>The provider classes, {@code ZstdCompressor}, {@code ZstdDecompressor}, and the
 * generated FFM bindings in {@code io.nasumilu.compression.zstd.ffm} stay inside this
 * module. The FFM package is omitted from the published Javadoc.
 *
 * <p>{@code build()} creates a {@code ZSTD_CCtx} or {@code ZSTD_DCtx} and applies the
 * stored parameters. Later {@code compress} or {@code decompress} calls reuse that
 * context. {@link io.nasumilu.compression.Compressor#close()} and
 * {@link io.nasumilu.compression.Decompressor#close()} free it. A call after
 * {@code close()} throws {@link IllegalStateException}. The context is also freed if
 * the instance becomes unreachable before {@code close()}. One instance is for one
 * thread at a time. A {@code null} argument throws {@link NullPointerException}.
 * A zero-length compressed buffer decompresses to an empty result. A frame whose
 * header is invalid throws {@link IllegalArgumentException}. A frame that omits the
 * uncompressed size throws {@link IllegalArgumentException}. A checksum mismatch, a
 * dictionary id on the frame, or any other decoder failure throws
 * {@link IllegalArgumentException} and includes the text from {@code ZSTD_getErrorName}.
 * A native compress failure throws {@link IllegalStateException} with that same text.
 * This binding loads no dictionary.
 *
 * <p>The native library {@code zstd} for Linux, macOS, and Windows ({@code x86_64} and
 * {@code aarch64}) is packed in this module and loaded on first use from
 * {@code /native/zstd}. The build defines {@code ZSTD_MULTITHREAD}, so a positive
 * worker count starts real worker threads. Launch the JVM with
 * {@code --enable-native-access=nasumilu.zstd.compression}. An unsupported operating
 * system or architecture fails when the library loads, and a missing bundled library
 * fails with {@link UnsatisfiedLinkError}.
 */
@NullMarked
module nasumilu.zstd.compression {
    requires org.jspecify;
    requires transitive nasumilu.compression;
    requires java.logging;

    exports io.nasumilu.compression.zstd;

    provides io.nasumilu.compression.spi.CompressionProvider
            with io.nasumilu.compression.zstd.internal.ZstdCompressionProvider;

    provides io.nasumilu.compression.spi.DecompressionProvider
            with io.nasumilu.compression.zstd.internal.ZstdDecompressionProvider;
}
