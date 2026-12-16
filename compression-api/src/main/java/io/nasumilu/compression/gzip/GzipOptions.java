/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.gzip;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.gzip.internal.GzipCompressor;

import java.util.zip.Deflater;

/**
 * Fluent builder for an RFC 1952 gzip {@link Compressor}.
 *
 * <p>Every setter is optional and returns this builder. {@link #build()} copies the
 * current level into a compressor that writes one gzip member on each
 * {@code compress} call. The member is a 10-byte header, a raw deflate body from
 * {@link Deflater} with the nowrap mode, and an 8-byte trailer. The header bytes
 * are fixed:
 * <ul>
 *   <li>{@code 1F 8B}, the gzip magic number.</li>
 *   <li>Compression method {@code 8} (deflate).</li>
 *   <li>Flags {@code 0}. The member carries no text hint, header CRC, extra field,
 *       file name, or comment.</li>
 *   <li>Modification time {@code 0}.</li>
 *   <li>Extra flags {@code 0}. The level is not written into this byte.</li>
 *   <li>Operating system {@code 255}, which RFC 1952 defines as unknown.</li>
 * </ul>
 * The trailer is little-endian. The first four bytes are the CRC32 of the
 * uncompressed input, from {@link java.util.zip.CRC32}. The next four bytes are
 * the uncompressed length modulo {@code 2^32} (ISIZE).
 *
 * <pre>{@code
 * try (Compressor gzip = Compressor.with(GzipOptions.class)
 *         .level(6)
 *         .build()) {
 *     byte[] compressed = gzip.compress(data);
 * }
 * }</pre>
 *
 * <p>{@link Compressor#with(Class) Compressor.with(GzipOptions.class)} looks up
 * {@code GzipCompressionProvider} and returns a builder at the default level.
 * {@link Compressor#with(Class, java.util.function.Consumer)
 * Compressor.with(GzipOptions.class, customizer)} applies the customizer and then
 * calls {@link #build()}. {@code new GzipOptions()} starts from that same default
 * when the caller already has this class.
 *
 * <p>The default level is {@code -1}, {@link Deflater#DEFAULT_COMPRESSION}. The JDK
 * treats that value as level {@code 6}. {@code level} also accepts {@code 0}
 * through {@code 9}. Level {@code 0} stores the payload in deflate blocks. Level
 * {@code 1} is the fastest deflate setting and level {@code 9} spends more CPU for
 * a smaller result.
 *
 * <p>The {@link Compressor} from {@link #build()} accepts the shared inputs. Each
 * call resets one {@link Deflater} and finishes one member on the calling thread.
 * A zero-length input still writes a complete member for empty content.
 * <ul>
 *   <li>{@link Compressor#compress(byte[])} returns a new byte array.</li>
 *   <li>{@link Compressor#compress(java.nio.ByteBuffer)} reads the bytes from the
 *       buffer's position to its limit. A direct buffer's remaining bytes are read
 *       from that buffer. A heap buffer's remaining bytes are copied first. The
 *       method returns a new direct buffer, flipped and ready to read, and, on
 *       return, sets the input buffer's position to its limit.</li>
 *   <li>{@link Compressor#compress(java.lang.foreign.MemorySegment, java.lang.foreign.Arena)}
 *       reads the whole segment, allocates the member in {@code outArena}, and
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
 * returns no bytes before the member is finished, {@code compress} throws
 * {@link IllegalStateException}. A segment or mapped file longer than
 * {@code Integer.MAX_VALUE} bytes throws {@link IllegalStateException}, because the
 * bytes are read through a {@link java.nio.ByteBuffer}. A confined segment or arena
 * must be accessible on the calling thread. This builder uses the JDK zlib
 * implementation. It loads no native library and does not need
 * {@code --enable-native-access}.
 *
 * @see GzipDecompressOptions
 * @see Compressor#with(Class)
 */
public final class GzipOptions implements CompressionOptions {
    private int level = Deflater.DEFAULT_COMPRESSION; // -1 (defaults to level 6)

    /**
     * Creates a builder whose level is {@link Deflater#DEFAULT_COMPRESSION}
     * ({@code -1}), which the JDK treats as level {@code 6}.
     */
    public GzipOptions() {
    }

    /**
     * Sets the deflate level written into each gzip member.
     *
     * <p>{@code -1} selects {@link Deflater#DEFAULT_COMPRESSION}, which the JDK
     * treats as level {@code 6}. {@code 0} stores the payload. {@code 1} is the
     * fastest deflate setting and {@code 9} spends more CPU for a smaller result.
     * The level changes the deflate blocks. The 10-byte gzip header stays the same,
     * including extra flags {@code 0}.
     *
     * @param level {@code -1}, or a level from {@code 0} through {@code 9}
     * @return this builder
     * @throws IllegalArgumentException if {@code level} is outside {@code -1} and
     *         {@code 0..9}. The message starts with
     *         {@code GZIP compression level must be between -1 and 9: }.
     */
    public GzipOptions level(int level) {
        if (level < -1 || level > 9) {
            throw new IllegalArgumentException("GZIP compression level must be between -1 and 9: " + level);
        }
        this.level = level;
        return this;
    }

    /**
     * Returns a {@link Compressor} that writes one gzip member per {@code compress}
     * call, using the level stored here.
     *
     * <p>The compressor copies that level at this call and holds one
     * {@link java.util.zip.Deflater}. Later changes to this builder do not affect
     * the returned engine.
     *
     * @return a gzip compressor for the current level
     * @see #level(int)
     */
    @Override
    public Compressor build() {
        return new GzipCompressor(level);
    }
}
