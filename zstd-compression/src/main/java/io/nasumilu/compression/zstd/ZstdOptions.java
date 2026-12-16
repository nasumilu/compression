/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zstd;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.zstd.internal.ZstdCompressor;

import java.util.logging.Logger;

/**
 * Fluent builder for a Zstandard {@link Compressor}.
 *
 * <p>Every setter is optional and returns this builder. {@link #build()} copies the
 * current level, checksum flag, worker count, long-distance matching switch, and
 * window log into a {@code ZSTD_CCtx}. Each {@code compress} call writes one finished
 * Zstandard frame with the bundled Zstandard 1.6.0 library. The compressor keeps the
 * settings from the {@link #build()} call that created it and reuses that context.
 * {@code ZSTD_compress2} knows the input length, and the content-size flag stays at
 * its default, so the frame header stores the uncompressed size.
 *
 * <pre>{@code
 * try (Compressor zstd = Compressor.with(ZstdOptions.class)
 *         .level(6)
 *         .checksum(true)
 *         .workers(4)
 *         .longDistanceMatching(true)
 *         .build()) {
 *     byte[] compressed = zstd.compress(data);
 * }
 * }</pre>
 *
 * <p>{@link Compressor#with(Class) Compressor.with(ZstdOptions.class)} looks up
 * {@code ZstdCompressionProvider} and returns a builder at the defaults below.
 * {@link Compressor#with(Class, java.util.function.Consumer)
 * Compressor.with(ZstdOptions.class, customizer)} applies the customizer and then
 * calls {@link #build()}. {@code new ZstdOptions()} starts from those same defaults
 * when the caller already has this class.
 *
 * <p>Defaults:
 * <ul>
 *   <li>Level {@code 3}. {@link #build()} accepts the range reported by
 *       {@code ZSTD_minCLevel()} and {@code ZSTD_maxCLevel()}. The bundled 1.6.0
 *       library reports {@code -131072} through {@code 22}. Level {@code 0} selects
 *       Zstandard's own default, which is also level {@code 3}. A negative level
 *       compresses faster and produces a weaker ratio. Levels {@code 20} through
 *       {@code 22} are the ultra levels and reserve more memory.</li>
 *   <li>Checksum {@code false}. {@code true} appends a 32-bit content checksum, the
 *       low 32 bits of xxHash64. A decompressor from {@link ZstdDecompressOptions}
 *       checks that value.</li>
 *   <li>Workers {@code 0}. Compression runs on the calling thread.</li>
 *   <li>Long distance matching {@code false}. The native switch stays on automatic.
 *       Zstandard enables it when the strategy for the level is {@code btopt} or
 *       stronger, which begins at level {@code 16}, and the window log chosen for
 *       that input is at least {@code 27}. The defaults leave it off.</li>
 *   <li>Window log {@code 0}. Zstandard chooses the back-reference window from the
 *       level and the input size.</li>
 * </ul>
 *
 * <p>The {@link Compressor} from {@link #build()} accepts the shared inputs:
 * <ul>
 *   <li>{@link Compressor#compress(byte[])} returns a new byte array.</li>
 *   <li>{@link Compressor#compress(java.nio.ByteBuffer)} reads the bytes from the
 *       buffer's position to its limit. A direct buffer's remaining bytes are read
 *       from that buffer. A heap buffer's remaining bytes are copied first. The
 *       method returns a new direct buffer, flipped and ready to read, and sets the
 *       input buffer's position to its limit.</li>
 *   <li>{@link Compressor#compress(java.lang.foreign.MemorySegment, java.lang.foreign.Arena)}
 *       allocates the compressed bytes in {@code outArena} and returns the slice
 *       that holds them.</li>
 *   <li>{@link Compressor#compress(java.nio.file.Path, java.nio.file.Path)} maps the
 *       source file, compresses that mapping, and writes the destination, creating
 *       the file or truncating an existing one. It throws {@link java.io.IOException}
 *       when a path cannot be opened, mapped, or written.</li>
 * </ul>
 *
 * <p>A {@code null} argument to {@code compress} throws {@link NullPointerException}.
 * When the native encoder reports failure, {@code compress} throws
 * {@link IllegalStateException} and includes the text from {@code ZSTD_getErrorName}.
 * {@link Compressor#close()} frees the {@code ZSTD_CCtx}. A {@code compress} call
 * after {@code close()} throws {@link IllegalStateException}. The context is also
 * freed if the compressor becomes unreachable before {@code close()}. One compressor
 * is for one thread at a time. {@link #build()} loads the bundled {@code zstd}
 * library the first time this module uses it. Supported platforms and the required
 * {@code --enable-native-access=nasumilu.zstd.compression} flag are described on
 * the {@code nasumilu.zstd.compression} module.
 *
 * @see ZstdDecompressOptions
 * @see Compressor#with(Class)
 */
public final class ZstdOptions implements CompressionOptions {

    private static final Logger log = Logger.getLogger(ZstdOptions.class.getName());

    private int level = 3;
    private boolean checksum = false;
    private int workers = 0;
    private boolean longDistanceMatching = false;
    private int windowLog = 0; // 0 = automatic based on level/source size

    /**
     * Creates a builder with level {@code 3}, checksum off, {@code 0} workers,
     * long distance matching on automatic, and an automatic window log.
     */
    public ZstdOptions() {
    }

    /**
     * Sets the compression level, {@code ZSTD_c_compressionLevel}.
     *
     * <p>The value is stored as given. {@link #build()} reads {@code ZSTD_minCLevel()}
     * and {@code ZSTD_maxCLevel()} from the loaded library and rejects a level outside
     * that range. The bundled Zstandard 1.6.0 library reports {@code -131072} through
     * {@code 22}. The builder default is {@code 3}.
     * <ul>
     *   <li>{@code 0} selects {@code ZSTD_CLEVEL_DEFAULT}, which is level {@code 3}.</li>
     *   <li>A negative level compresses faster and produces a weaker ratio. The lower
     *       the level, the faster the compression.</li>
     *   <li>{@code 1} through {@code 19} spend more CPU for a stronger ratio as the
     *       level rises.</li>
     *   <li>{@code 20} through {@code 22} are the ultra levels and reserve more memory.</li>
     * </ul>
     *
     * @param level compression level accepted by the loaded library
     * @return this builder
     * @see #build()
     */
    public ZstdOptions level(int level) {
        this.level = level;
        return this;
    }

    /**
     * Writes or omits the frame content checksum, {@code ZSTD_c_checksumFlag}.
     *
     * <p>When {@code checksum} is {@code true}, the frame ends with the low 32 bits
     * of xxHash64 over the original bytes. The builder default is {@code false}.
     * A decompressor from {@link ZstdDecompressOptions} checks a checksum that is
     * present. A mismatch fails that {@code decompress} call.
     *
     * @param checksum {@code true} to append the content checksum
     * @return this builder
     */
    public ZstdOptions checksum(boolean checksum) {
        this.checksum = checksum;
        return this;
    }

    /**
     * Sets the worker count, {@code ZSTD_c_nbWorkers}.
     *
     * <p>{@code 0}, the builder default, compresses on the calling thread. A positive
     * count starts that many worker threads. The bundled library is built with
     * {@code ZSTD_MULTITHREAD} and clamps a count above {@code 256} to {@code 256}.
     * Zstandard keeps an input of {@code 512} KiB or smaller on the calling thread,
     * which is its minimum job size. More workers can raise throughput on a large
     * input and use more memory.
     *
     * @param workers worker count, {@code 0} or greater
     * @return this builder
     * @throws IllegalArgumentException if {@code workers} is negative
     */
    public ZstdOptions workers(int workers) {
        if (workers < 0) {
            throw new IllegalArgumentException("Zstd workers must be >= 0: " + workers);
        }
        this.workers = workers;
        return this;
    }

    /**
     * Sets long distance matching, {@code ZSTD_c_enableLongDistanceMatching}.
     *
     * <p>Long distance matching looks for large matches far apart. It helps a big,
     * repetitive input and raises memory use.
     * <ul>
     *   <li>{@code true} stores {@code ZSTD_ps_enable} and forces the search on.
     *       When {@link #windowLog(int)} is still {@code 0}, the window starts at
     *       {@code 128} MiB (window log {@code 27}). Zstandard can shrink that window
     *       when the input is small. A window log set by the caller replaces the
     *       {@code 128} MiB starting point.</li>
     *   <li>{@code false}, the builder default, stores {@code ZSTD_ps_auto}.
     *       Zstandard enables the search for a call whose strategy is {@code btopt}
     *       or stronger, which begins at level {@code 16}, and whose window log is
     *       at least {@code 27}. Level {@code 3} with an automatic window leaves the
     *       search off.</li>
     * </ul>
     *
     * @param longDistanceMatching {@code true} to force long distance matching on
     * @return this builder
     * @see #windowLog(int)
     * @see #level(int)
     */
    @SuppressWarnings("unused")
    public ZstdOptions longDistanceMatching(boolean longDistanceMatching) {
        this.longDistanceMatching = longDistanceMatching;
        return this;
    }

    /**
     * Sets the maximum back-reference distance, {@code ZSTD_c_windowLog}.
     *
     * <p>The window length in bytes is {@code 1 << windowLog}: {@code 1} KiB at
     * {@code 10}, {@code 128} MiB at {@code 27}, and {@code 2} GiB at {@code 31}.
     * {@code 0}, the builder default, leaves the choice to Zstandard, which picks a
     * window from the level and the input size. Any other accepted value is stored
     * as given. A larger window can improve the ratio on a long input, and a
     * decompressor must accept a window of that size. Zstandard can shrink the
     * window when the input is smaller than the configured length. The length that
     * is used is what the frame header records.
     *
     * <p>{@link #longDistanceMatching(boolean) longDistanceMatching(true)} with this
     * value still {@code 0} starts the window at {@code 128} MiB.
     *
     * @param windowLog {@code 0}, or a window logarithm from {@code 10} to {@code 31}
     * @return this builder
     * @throws IllegalArgumentException if {@code windowLog} is neither {@code 0} nor
     *         in {@code 10..31}
     */
    public ZstdOptions windowLog(int windowLog) {
        if (windowLog != 0 && (windowLog < 10 || windowLog > 31)) {
            throw new IllegalArgumentException("Zstd windowLog must be 0 or between 10 and 31: " + windowLog);
        }
        this.windowLog = windowLog;
        return this;
    }

    /**
     * Returns a {@link Compressor} that writes one finished Zstandard frame per
     * {@code compress} call, using the level, checksum, workers, long distance
     * matching, and window log stored here.
     *
     * <p>The compressor copies those values at this call. The first successful call
     * in this module loads the bundled native library. The level is checked against
     * {@code ZSTD_minCLevel()} and {@code ZSTD_maxCLevel()} before the
     * {@code ZSTD_CCtx} is created.
     *
     * @return a Zstandard compressor for the current settings
     * @throws IllegalArgumentException if {@link #level(int) level} is outside the
     *         range reported by the loaded library
     * @throws IllegalStateException if the native library rejects a parameter
     * @throws OutOfMemoryError if the {@code ZSTD_CCtx} cannot be allocated
     * @see #level(int)
     * @see #checksum(boolean)
     * @see #workers(int)
     * @see #longDistanceMatching(boolean)
     * @see #windowLog(int)
     */
    @Override
    public Compressor build() {
        log.info(() -> "Building Lz4Options with effective settings: level=%d, checksum=%s, workers=%d, longDistanceMatching=%s, windowLog=%d".formatted(
                level, checksum, workers, longDistanceMatching, windowLog
        ));
        return new ZstdCompressor(level, checksum, workers, longDistanceMatching, windowLog);
    }
}
