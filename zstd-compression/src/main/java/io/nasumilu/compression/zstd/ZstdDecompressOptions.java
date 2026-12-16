/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zstd;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.zstd.internal.ZstdDecompressor;

import java.util.logging.Logger;

/**
 * Builder for a Zstandard {@link Decompressor}.
 *
 * <p>The only setting is the maximum window log. Compression level, checksum,
 * workers, and long distance matching are compressor or frame settings.
 * {@link #build()} copies {@code maxWindowLog} into a {@code ZSTD_DCtx}. Each
 * {@code decompress} call reads one finished frame with the bundled Zstandard 1.6.0
 * library and reuses that context. The decoder needs the uncompressed size in the
 * frame header. Frames written by {@link ZstdOptions} store that size.
 *
 * <pre>{@code
 * try (Decompressor zstd = Decompressor.with(ZstdDecompressOptions.class)
 *         .maxWindowLog(27)
 *         .build()) {
 *     byte[] restored = zstd.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>{@link Decompressor#with(Class) Decompressor.with(ZstdDecompressOptions.class)}
 * looks up {@code ZstdDecompressionProvider} and returns a builder at the default
 * below. {@code new ZstdDecompressOptions()} starts the same builder when the caller
 * already has this class.
 *
 * <p>The default {@code maxWindowLog} is {@code 0}, which leaves the context at
 * Zstandard's default maximum, window log {@code 27} ({@code 128} MiB). The value is
 * stored as {@code ZSTD_d_windowLogMax}. Zstandard applies that cap when a streaming
 * decoder allocates its internal window buffer. {@code decompress} calls
 * {@code ZSTD_decompressDCtx} and writes into the output buffer supplied for that
 * call. A frame window above window log {@code 31} fails on the shipped 64-bit
 * libraries, which is {@code ZSTD_WINDOWLOG_MAX} for those builds.
 *
 * <p>The {@link Decompressor} from {@link #build()} accepts the shared inputs:
 * <ul>
 *   <li>{@link Decompressor#decompress(byte[])} returns a new byte array.</li>
 *   <li>{@link Decompressor#decompress(java.nio.ByteBuffer)} reads the bytes from the
 *       buffer's position to its limit. A direct buffer's remaining bytes are read
 *       from that buffer. A heap buffer's remaining bytes are copied first. The
 *       method returns a new direct buffer, flipped and ready to read, and sets the
 *       input buffer's position to its limit.</li>
 *   <li>{@link Decompressor#decompress(java.lang.foreign.MemorySegment, java.lang.foreign.Arena)}
 *       allocates the restored bytes in {@code outArena} and returns that segment.</li>
 *   <li>{@link Decompressor#decompress(java.nio.file.Path, java.nio.file.Path)} maps the
 *       source file, decompresses that mapping, and writes the destination, creating
 *       the file or truncating an existing one. It throws {@link java.io.IOException}
 *       when a path cannot be opened, mapped, or written.</li>
 * </ul>
 *
 * <p>A {@code null} argument throws {@link NullPointerException}. A zero-length
 * compressed buffer decompresses to an empty result. A frame whose header is invalid
 * throws {@link IllegalArgumentException}. A frame that omits the uncompressed size
 * throws {@link IllegalArgumentException} with the message
 * {@code Zstd frame does not include uncompressed content size; streaming decompression required}.
 * When the frame carries a content checksum, the decoder compares it with the low
 * 32 bits of xxHash64 over the restored bytes. A mismatch, a non-zero dictionary id,
 * or any other decoder failure throws {@link IllegalArgumentException} and includes
 * the text from {@code ZSTD_getErrorName}. This builder loads no dictionary.
 * {@link Decompressor#close()} frees the {@code ZSTD_DCtx}. A {@code decompress} call
 * after {@code close()} throws {@link IllegalStateException}. The context is also
 * freed if the decompressor becomes unreachable before {@code close()}. One
 * decompressor is for one thread at a time. {@link #build()} loads the bundled
 * {@code zstd} library the first time this module uses it. Supported platforms and
 * the required {@code --enable-native-access=nasumilu.zstd.compression} flag are
 * described on the {@code nasumilu.zstd.compression} module.
 *
 * @see ZstdOptions
 */
public final class ZstdDecompressOptions implements DecompressionOptions {

    private static final Logger log = Logger.getLogger(ZstdDecompressOptions.class.getName());

    private int maxWindowLog = 0; // 0 = Zstd default limit

    /**
     * Creates a builder that leaves {@code ZSTD_d_windowLogMax} at Zstandard's
     * default, window log {@code 27}.
     */
    public ZstdDecompressOptions() {
    }

    /**
     * Sets the maximum window logarithm stored on the decompression context,
     * {@code ZSTD_d_windowLogMax}.
     *
     * <p>The window length in bytes is {@code 1 << maxWindowLog}. {@code 0}, the
     * builder default, skips the native call and leaves the context limit at window
     * log {@code 27} ({@code 128} MiB). Any other accepted value is stored on the
     * context. Zstandard uses the stored limit when a streaming decoder allocates
     * its internal window buffer. {@code decompress} calls {@code ZSTD_decompressDCtx},
     * which writes into the output buffer supplied for that call. Set this at least
     * as high as the window log used to compress when a streaming decoder will read
     * the same frame.
     *
     * @param maxWindowLog {@code 0}, or a window logarithm from {@code 10} to {@code 31}
     * @return this builder
     * @throws IllegalArgumentException if {@code maxWindowLog} is neither {@code 0}
     *         nor in {@code 10..31}
     */
    @SuppressWarnings("unused")
    public ZstdDecompressOptions maxWindowLog(int maxWindowLog) {
        if (maxWindowLog != 0 && (maxWindowLog < 10 || maxWindowLog > 31)) {
            throw new IllegalArgumentException("Zstd maxWindowLog must be 0 or between 10 and 31: " + maxWindowLog);
        }
        this.maxWindowLog = maxWindowLog;
        return this;
    }

    /**
     * Returns a {@link Decompressor} that reads one finished Zstandard frame per
     * {@code decompress} call.
     *
     * <p>The decompressor copies {@code maxWindowLog} at this call and applies it
     * when the value is greater than {@code 0}. The first successful call in this
     * module loads the bundled native library.
     *
     * @return a Zstandard decompressor for the current settings
     * @throws IllegalStateException if the native library rejects {@code maxWindowLog}
     * @throws OutOfMemoryError if the {@code ZSTD_DCtx} cannot be allocated
     * @see #maxWindowLog(int)
     */
    @Override
    public Decompressor build() {
        log.info(() -> "Building ZstdDecompressOptions with effective settings: maxWindowLog=%d".formatted(maxWindowLog));
        return new ZstdDecompressor(maxWindowLog);
    }
}
