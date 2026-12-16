/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zlib;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.zlib.internal.ZlibDecompressor;

/**
 * Fluent builder for a zlib or raw-deflate {@link Decompressor}.
 *
 * <p>{@link #nowrap(boolean)} is the only setting. It selects the same wrapper
 * {@link ZlibOptions} wrote. The default reads an RFC 1950 zlib stream. Level and
 * {@link ZlibStrategy} are stored in the deflate blocks and are not settings on
 * this builder.
 *
 * <pre>{@code
 * try (Decompressor zlib = Decompressor.with(ZlibDecompressOptions.class)
 *         .nowrap(false)
 *         .build()) {
 *     byte[] restored = zlib.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>{@link Decompressor#with(Class) Decompressor.with(ZlibDecompressOptions.class)}
 * looks up {@code ZlibDecompressionProvider} and returns a builder that expects a
 * zlib wrapper. {@code new ZlibDecompressOptions()} starts from that same default
 * when the caller already has this class.
 *
 * <p>Each {@code decompress} call reads one stream on the calling thread through
 * {@link java.util.zip.Inflater}. A zero-length buffer returns an empty result.
 * With {@code nowrap} {@code false}, the stream is an RFC 1950 zlib member and the
 * inflater checks the Adler-32 trailer. With {@code nowrap} {@code true}, the
 * stream is raw RFC 1951 deflate. A truncated stream, a preset dictionary, bytes
 * left after the inflater finishes, or a {@link java.util.zip.DataFormatException}
 * throws {@link IllegalArgumentException}. One call reads one stream. Bytes after
 * that stream are rejected, so a buffer of concatenated members fails.
 *
 * <p>The {@link Decompressor} from {@link #build()} accepts the shared inputs.
 * <ul>
 *   <li>{@link Decompressor#decompress(byte[])} returns a new byte array.</li>
 *   <li>{@link Decompressor#decompress(java.nio.ByteBuffer)} reads the bytes from
 *       the buffer's position to its limit. A direct buffer's remaining bytes are
 *       read from that buffer. A heap buffer's remaining bytes are copied first.
 *       The method returns a new direct buffer, flipped and ready to read, and,
 *       on return, sets the input buffer's position to its limit.</li>
 *   <li>{@link Decompressor#decompress(java.lang.foreign.MemorySegment, java.lang.foreign.Arena)}
 *       reads the whole segment, allocates the restored bytes in {@code outArena},
 *       and returns that segment.</li>
 *   <li>{@link Decompressor#decompress(java.nio.file.Path, java.nio.file.Path)} maps
 *       the source file, decompresses that mapping, and writes the destination,
 *       creating the file or truncating an existing one. It throws
 *       {@link java.io.IOException} when a path cannot be opened, mapped, or written.</li>
 * </ul>
 *
 * <p>A {@code null} argument throws {@link NullPointerException}. The engine holds
 * one {@link java.util.zip.Inflater} and is not safe for concurrent
 * {@code decompress} calls. {@link Decompressor#close()} ends that inflater. A
 * second close returns immediately. A {@code decompress} call after close throws
 * {@link IllegalStateException}. A cleaner also ends the inflater when
 * {@code close} is skipped. A segment or mapped file longer than
 * {@code Integer.MAX_VALUE} bytes throws {@link IllegalStateException}, because the
 * bytes are read through a {@link java.nio.ByteBuffer}. A confined segment or arena
 * must be accessible on the calling thread. This builder uses the JDK zlib
 * implementation. It loads no native library and does not need
 * {@code --enable-native-access}.
 *
 * @see ZlibOptions
 * @see Decompressor#with(Class)
 */
public final class ZlibDecompressOptions implements DecompressionOptions {
    private boolean nowrap = false;

    /**
     * Creates a builder that reads an RFC 1950 zlib stream.
     */
    public ZlibDecompressOptions() {
    }

    /**
     * Sets whether the input is raw deflate.
     *
     * <p>When {@code nowrap} is {@code false}, the builder default, the input is an
     * RFC 1950 zlib member and the inflater checks the Adler-32 trailer. When
     * {@code nowrap} is {@code true}, the input is a raw RFC 1951 deflate stream.
     * The value must match {@link ZlibOptions#nowrap(boolean)} for a stream this
     * module wrote. A mismatch fails while the stream is inflated.
     *
     * @param nowrap {@code true} for raw deflate, {@code false} for an RFC 1950
     *               zlib wrapper
     * @return this builder
     */
    public ZlibDecompressOptions nowrap(boolean nowrap) {
        this.nowrap = nowrap;
        return this;
    }

    /**
     * Returns a {@link Decompressor} that reads one zlib or raw-deflate stream per
     * {@code decompress} call, using the wrapper mode stored here.
     *
     * <p>The decompressor copies that mode at this call and holds one
     * {@link java.util.zip.Inflater}. Later changes to this builder do not affect
     * the returned engine.
     *
     * @return a zlib decompressor for the current settings
     * @see #nowrap(boolean)
     */
    @Override
    public Decompressor build() {
        return new ZlibDecompressor(nowrap);
    }
}
