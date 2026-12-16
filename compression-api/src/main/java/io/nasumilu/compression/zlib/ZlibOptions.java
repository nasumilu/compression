/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zlib;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.zlib.internal.ZlibCompressor;

import java.util.Objects;
import java.util.zip.Deflater;

/**
 * Fluent builder for a zlib or raw-deflate {@link Compressor}.
 *
 * <p>Every setter is optional and returns this builder. {@link #build()} copies the
 * current level, {@link ZlibStrategy}, and wrapper mode into a compressor that
 * writes one stream on each {@code compress} call. The stream comes from
 * {@link Deflater}.
 *
 * <p>With {@code nowrap} {@code false}, the builder default, the stream is an
 * RFC 1950 zlib wrapper: a CMF/FLG header and an Adler-32 trailer around a
 * deflate body. With {@code nowrap} {@code true}, the stream is raw RFC 1951
 * deflate, with no header and no Adler-32. A decompressor from
 * {@link ZlibDecompressOptions} must use the same {@code nowrap} value.
 *
 * <pre>{@code
 * try (Compressor zlib = Compressor.with(ZlibOptions.class)
 *         .level(6)
 *         .strategy(ZlibStrategy.DEFAULT)
 *         .nowrap(false)
 *         .build()) {
 *     byte[] compressed = zlib.compress(data);
 * }
 * }</pre>
 *
 * <p>{@link Compressor#with(Class) Compressor.with(ZlibOptions.class)} looks up
 * {@code ZlibCompressionProvider} and returns a builder at the defaults below.
 * {@link Compressor#with(Class, java.util.function.Consumer)
 * Compressor.with(ZlibOptions.class, customizer)} applies the customizer and then
 * calls {@link #build()}. {@code new ZlibOptions()} starts from those same defaults
 * when the caller already has this class.
 *
 * <p>Defaults:
 * <ul>
 *   <li>Level {@code -1}, {@link Deflater#DEFAULT_COMPRESSION}. The JDK treats that
 *       value as level {@code 6}. Accepted values are {@code -1} and {@code 0}
 *       through {@code 9}. Level {@code 0} stores the payload.</li>
 *   <li>Strategy {@link ZlibStrategy#DEFAULT}.</li>
 *   <li>{@code nowrap} {@code false}, an RFC 1950 zlib wrapper.</li>
 * </ul>
 *
 * <p>The {@link Compressor} from {@link #build()} accepts the shared inputs. Each
 * call resets one {@link Deflater} and finishes one stream on the calling thread.
 * A zero-length input still writes a complete stream for empty content.
 * <ul>
 *   <li>{@link Compressor#compress(byte[])} returns a new byte array.</li>
 *   <li>{@link Compressor#compress(java.nio.ByteBuffer)} reads the bytes from the
 *       buffer's position to its limit. A direct buffer's remaining bytes are read
 *       from that buffer. A heap buffer's remaining bytes are copied first. The
 *       method returns a new direct buffer, flipped and ready to read, and, on
 *       return, sets the input buffer's position to its limit.</li>
 *   <li>{@link Compressor#compress(java.lang.foreign.MemorySegment, java.lang.foreign.Arena)}
 *       reads the whole segment, allocates the stream in {@code outArena}, and
 *       returns the slice that holds the bytes written.</li>
 *   <li>{@link Compressor#compress(java.nio.file.Path, java.nio.file.Path)} maps the
 *       source file, compresses that mapping, and writes the destination, creating
 *       the file or truncating an existing one. It throws {@link java.io.IOException}
 *       when a path cannot be opened, mapped, or written.</li>
 * </ul>
 *
 * <p>A {@code null} argument throws {@link NullPointerException}. The engine holds
 * one {@link Deflater} and is not safe for concurrent {@code compress} calls.
 * {@link Compressor#close()} ends that deflater. A second close returns immediately.
 * A {@code compress} call after close throws {@link IllegalStateException}. A
 * cleaner also ends the deflater when {@code close} is skipped. If the deflater
 * returns no bytes before the stream is finished, {@code compress} throws
 * {@link IllegalStateException}. A segment or mapped file longer than
 * {@code Integer.MAX_VALUE} bytes throws {@link IllegalStateException}, because the
 * bytes are read through a {@link java.nio.ByteBuffer}. A confined segment or arena
 * must be accessible on the calling thread. This builder uses the JDK zlib
 * implementation. It loads no native library and does not need
 * {@code --enable-native-access}.
 *
 * @see ZlibStrategy
 * @see ZlibDecompressOptions
 * @see Compressor#with(Class)
 */
public final class ZlibOptions implements CompressionOptions {
    private int level = Deflater.DEFAULT_COMPRESSION; // -1 (defaults to level 6)
    private ZlibStrategy strategy = ZlibStrategy.DEFAULT;
    private boolean nowrap = false; // false = RFC 1950 Zlib header + Adler-32; true = raw RFC 1951 Deflate

    /**
     * Creates a builder with level {@code -1} (JDK level {@code 6}),
     * {@link ZlibStrategy#DEFAULT}, and an RFC 1950 zlib wrapper.
     */
    public ZlibOptions() {
    }

    /**
     * Sets the deflate level written into each stream.
     *
     * <p>{@code -1} selects {@link Deflater#DEFAULT_COMPRESSION}, which the JDK
     * treats as level {@code 6}. {@code 0} stores the payload. {@code 1} is the
     * fastest deflate setting and {@code 9} spends more CPU for a smaller result.
     *
     * @param level {@code -1}, or a level from {@code 0} through {@code 9}
     * @return this builder
     * @throws IllegalArgumentException if {@code level} is outside {@code -1} and
     *         {@code 0..9}. The message starts with
     *         {@code Zlib compression level must be between -1 and 9: }.
     */
    public ZlibOptions level(int level) {
        if (level < -1 || level > 9) {
            throw new IllegalArgumentException("Zlib compression level must be between -1 and 9: " + level);
        }
        this.level = level;
        return this;
    }

    /**
     * Sets the deflate strategy passed to {@link Deflater#setStrategy(int)}.
     *
     * <p>{@link ZlibStrategy#DEFAULT} balances LZ77 matching and Huffman coding.
     * {@link ZlibStrategy#FILTERED} favors Huffman coding for data that a predictor
     * has already made small, such as PNG scanline filters.
     * {@link ZlibStrategy#HUFFMAN_ONLY} skips LZ77 matching. The strategy is stored
     * on the engine at {@link #build()} and kept across {@code Deflater.reset()}.
     *
     * @param strategy the deflate strategy
     * @return this builder
     * @throws NullPointerException if {@code strategy} is {@code null}. The message
     *         is {@code strategy must not be null}.
     */
    public ZlibOptions strategy(ZlibStrategy strategy) {
        this.strategy = Objects.requireNonNull(strategy, "strategy must not be null");
        return this;
    }

    /**
     * Sets whether the stream omits the zlib wrapper.
     *
     * <p>When {@code nowrap} is {@code false}, the builder default, each call writes
     * an RFC 1950 zlib member: a CMF/FLG header, a deflate body, and an Adler-32
     * trailer. When {@code nowrap} is {@code true}, each call writes a raw RFC 1951
     * deflate stream and omits that header and trailer.
     * {@link ZlibDecompressOptions#nowrap(boolean)} must use the same value to read
     * the stream back.
     *
     * @param nowrap {@code true} for raw deflate, {@code false} for an RFC 1950
     *               zlib wrapper
     * @return this builder
     */
    public ZlibOptions nowrap(boolean nowrap) {
        this.nowrap = nowrap;
        return this;
    }

    /**
     * Returns a {@link Compressor} that writes one zlib or raw-deflate stream per
     * {@code compress} call, using the level, strategy, and wrapper mode stored here.
     *
     * <p>The compressor copies those values at this call and holds one
     * {@link Deflater}. Later changes to this builder do not affect the returned
     * engine.
     *
     * @return a zlib compressor for the current settings
     * @see #level(int)
     * @see #strategy(ZlibStrategy)
     * @see #nowrap(boolean)
     */
    @Override
    public Compressor build() {
        return new ZlibCompressor(level, strategy.nativeCode(), nowrap);
    }
}
