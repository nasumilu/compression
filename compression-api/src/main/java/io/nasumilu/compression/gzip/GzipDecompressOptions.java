/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.gzip;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.gzip.internal.GzipDecompressor;

/**
 * Fluent builder for an RFC 1952 gzip {@link Decompressor}.
 *
 * <p>{@link #verifyChecksum(boolean)} is the only setting. The compressor in
 * {@link GzipOptions} writes the header layout. This builder chooses whether the
 * trailer CRC32 and ISIZE are checked. The default checks both.
 *
 * <pre>{@code
 * try (Decompressor gzip = Decompressor.with(GzipDecompressOptions.class)
 *         .verifyChecksum(true)
 *         .build()) {
 *     byte[] restored = gzip.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>{@link Decompressor#with(Class) Decompressor.with(GzipDecompressOptions.class)}
 * looks up {@code GzipDecompressionProvider} and returns a builder that verifies
 * the trailer. {@code new GzipDecompressOptions()} starts from that same default
 * when the caller already has this class.
 *
 * <p>Each {@code decompress} call reads one gzip member on the calling thread.
 * A zero-length buffer returns an empty result. Any other buffer shorter than
 * {@code 18} bytes throws {@link IllegalArgumentException}. The first two bytes
 * must be {@code 1F 8B}. The compression method must be {@code 8} (deflate). The
 * decoder skips the modification time, extra flags, and operating-system byte.
 * When the flag byte requests them, it also skips an extra field, a
 * NUL-terminated file name, a NUL-terminated comment, and a 2-byte header CRC.
 * The header CRC is skipped and is not compared. The last eight bytes of the
 * buffer are the trailer: CRC32, then ISIZE, both little-endian. The bytes
 * between the header and that trailer are inflated as one raw deflate stream
 * with {@link java.util.zip.Inflater} in nowrap mode.
 *
 * <p>When {@code verifyChecksum} is {@code true}, the CRC32 of the inflated bytes
 * must equal the trailer CRC32, and the inflated length modulo {@code 2^32} must
 * equal ISIZE. A mismatch throws {@link IllegalArgumentException}. When
 * {@code verifyChecksum} is {@code false}, those two checks are skipped. A
 * truncated deflate stream, a preset dictionary, or a
 * {@link java.util.zip.DataFormatException} still throws
 * {@link IllegalArgumentException}.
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
 * @see GzipOptions
 * @see Decompressor#with(Class)
 */
public final class GzipDecompressOptions implements DecompressionOptions {
    private boolean verifyChecksum = true;

    /**
     * Creates a builder that checks the gzip trailer CRC32 and ISIZE.
     */
    public GzipDecompressOptions() {
    }

    /**
     * Sets whether the trailer CRC32 and ISIZE are checked.
     *
     * <p>When {@code verifyChecksum} is {@code true}, the builder default, the
     * inflated bytes must match the trailer CRC32 and the inflated length modulo
     * {@code 2^32} must match ISIZE. A mismatch throws
     * {@link IllegalArgumentException}. When {@code verifyChecksum} is
     * {@code false}, those two checks are skipped. Header parsing and deflate
     * errors are unchanged. The 2-byte header CRC, when the member has one, is
     * skipped either way.
     *
     * @param verifyChecksum {@code true} to check CRC32 and ISIZE, {@code false}
     *                       to skip those trailer checks
     * @return this builder
     */
    @SuppressWarnings("unused")
    public GzipDecompressOptions verifyChecksum(boolean verifyChecksum) {
        this.verifyChecksum = verifyChecksum;
        return this;
    }

    /**
     * Returns a {@link Decompressor} that reads one gzip member per
     * {@code decompress} call, using the trailer policy stored here.
     *
     * <p>The decompressor copies that policy at this call and holds one
     * {@link java.util.zip.Inflater}. Later changes to this builder do not affect
     * the returned engine.
     *
     * @return a gzip decompressor for the current settings
     * @see #verifyChecksum(boolean)
     */
    @Override
    public Decompressor build() {
        return new GzipDecompressor(verifyChecksum);
    }
}
