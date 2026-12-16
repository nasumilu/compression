/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.lz4;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.lz4.internal.Lz4Decompressor;

import java.util.logging.Logger;

/**
 * Fluent builder for an LZ4 frame {@link Decompressor}.
 *
 * <p>{@link #skipChecksums(boolean)} is the only setting. Level, block size, block
 * mode, and the checksum flags are stored in the frame by {@link Lz4Options}, and
 * the decompressor reads them from the header. The builder default verifies every
 * xxHash32 value the frame carries.
 *
 * <pre>{@code
 * try (Decompressor lz4 = Decompressor.with(Lz4DecompressOptions.class)
 *         .skipChecksums(false)
 *         .build()) {
 *     byte[] restored = lz4.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>{@link Decompressor#with(Class) Decompressor.with(Lz4DecompressOptions.class)}
 * looks up {@code Lz4DecompressionProvider} and returns a builder with checksum
 * verification enabled. {@code new Lz4DecompressOptions()} starts from that same
 * default when the caller already has this class.
 *
 * <p>The {@link Decompressor} from {@link #build()} reads one LZ4 frame per
 * {@code decompress} call. The frame magic number is {@code 0x184D2204}. When the
 * header stores a content size, the call allocates that many bytes and decodes the
 * frame in one step. When the header omits the content size, as frames from the
 * {@code lz4} command-line tool often do, the call grows an output buffer while it
 * decodes. Frames written by {@link Lz4Options} store the content size whenever the
 * input length is greater than zero.
 * <ul>
 *   <li>{@link Decompressor#decompress(byte[])} returns a new byte array.</li>
 *   <li>{@link Decompressor#decompress(java.nio.ByteBuffer)} reads the bytes from
 *       the buffer's position to its limit. A direct buffer's remaining bytes are
 *       read from that buffer. A heap buffer's remaining bytes are copied first.
 *       The method returns a new direct buffer, flipped and ready to read, and
 *       sets the input buffer's position to its limit.</li>
 *   <li>{@link Decompressor#decompress(java.lang.foreign.MemorySegment, java.lang.foreign.Arena)}
 *       allocates the restored bytes in {@code outArena} and returns that segment.</li>
 *   <li>{@link Decompressor#decompress(java.nio.file.Path, java.nio.file.Path)} maps
 *       the source file, decompresses that mapping, and writes the destination,
 *       creating the file or truncating an existing one. It throws
 *       {@link java.io.IOException} when a path cannot be opened, mapped, or written.</li>
 * </ul>
 *
 * <p>A {@code null} argument throws {@link NullPointerException}. A zero-length
 * compressed buffer decompresses to an empty result. An {@code LZ4F} error,
 * including a failed header, block, or content checksum and a buffer that is not
 * an LZ4 frame, throws {@link IllegalArgumentException} and includes the name from
 * {@code LZ4F_getErrorName}. When the header stores a content size and the frame
 * is truncated, {@code decompress} throws {@link IllegalArgumentException}.
 * {@link #build()} creates one {@code LZ4F} decompression context.
 * {@link Decompressor#close()} frees that context, and a {@code decompress} call
 * after {@code close} throws {@link IllegalStateException}. A cleaner also frees
 * the context when {@code close} is skipped. {@link #build()} loads the bundled
 * {@code lz4} library the first time this module uses it. Supported platforms and
 * the required {@code --enable-native-access=nasumilu.lz4.compression} flag are
 * described on the {@code nasumilu.lz4.compression} module.
 *
 * @see Lz4Options
 * @see Decompressor#with(Class)
 */
public final class Lz4DecompressOptions implements DecompressionOptions {

    private static final Logger log = Logger.getLogger(Lz4DecompressOptions.class.getName());

    private boolean skipChecksums = false;

    /**
     * Creates a builder that verifies xxHash32 checksums present in the frame.
     */
    public Lz4DecompressOptions() {
    }

    /**
     * Sets whether frame checksums are verified, {@code LZ4F_decompressOptions_t.skipChecksums}.
     *
     * <p>When {@code skipChecksums} is {@code false}, the builder default, the
     * decoder checks the header checksum, each block checksum, and the content
     * checksum when the frame carries them. A failed check throws
     * {@link IllegalArgumentException}. When {@code skipChecksums} is {@code true},
     * those checks are skipped for the rest of the frame, which spends less CPU
     * on the digest. The bytes of the frame stay the same either way.
     *
     * @param skipChecksums {@code true} to skip xxHash32 verification, {@code false}
     *                      to verify checksums the frame carries
     * @return this builder
     */
    public Lz4DecompressOptions skipChecksums(boolean skipChecksums) {
        this.skipChecksums = skipChecksums;
        return this;
    }

    /**
     * Returns a {@link Decompressor} that reads one LZ4 frame per {@code decompress}
     * call, using the checksum policy stored here.
     *
     * <p>The decompressor copies that policy at this call and creates an
     * {@code LZ4F} decompression context. The first successful call in this module
     * loads the bundled native library. If the context cannot be created, this
     * method throws {@link IllegalArgumentException} and includes the name from
     * {@code LZ4F_getErrorName}.
     *
     * @return an LZ4 frame decompressor for the current settings
     * @throws IllegalArgumentException if {@code LZ4F_createDecompressionContext} fails
     * @see #skipChecksums(boolean)
     */
    @Override
    public Decompressor build() {
        log.info(() -> String.format(
                "Building Lz4DecompressOptions with effective settings: skipChecksums=%s",
                skipChecksums));
        return new Lz4Decompressor(skipChecksums);
    }
}
