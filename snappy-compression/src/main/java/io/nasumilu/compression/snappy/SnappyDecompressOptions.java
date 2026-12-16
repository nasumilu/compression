/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.snappy;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.snappy.internal.SnappyDecompressor;

import java.util.logging.Logger;

/**
 * Fluent builder for a Snappy {@link Decompressor}.
 *
 * <p>{@link #validateBuffer(boolean)} is the only setting. It chooses whether
 * {@code snappy_validate_compressed_buffer} scans the block before the output is
 * allocated. The builder default is {@code true}. The decompressor reads the
 * uncompressed length from the block preamble. A block written by
 * {@link SnappyOptions} is a raw Snappy block: a little-endian varint length,
 * then literals and backreferences, with no checksum.
 *
 * <pre>{@code
 * try (Decompressor snappy = Decompressor.with(SnappyDecompressOptions.class)
 *         .validateBuffer(true)
 *         .build()) {
 *     byte[] restored = snappy.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>{@link Decompressor#with(Class) Decompressor.with(SnappyDecompressOptions.class)}
 * looks up {@code SnappyDecompressionProvider} and returns a builder that validates
 * the block before allocating the output. {@code new SnappyDecompressOptions()}
 * starts from that same default when the caller already has this class.
 *
 * <p>The {@link Decompressor} from {@link #build()} reads one raw Snappy block per
 * {@code decompress} call:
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
 * compressed buffer decompresses to an empty result. A block that fails validation
 * throws {@link IllegalArgumentException} with the text
 * {@code Invalid or corrupted Snappy buffer} and the Snappy status code. A preamble
 * that cannot be read throws {@link IllegalArgumentException} with the text
 * {@code Failed to read Snappy uncompressed length} and the status code. A decode
 * failure throws {@link IllegalArgumentException} with the text
 * {@code Snappy decompression failed} and the status code. The status codes are
 * {@code 0} for {@code SNAPPY_OK}, {@code 1} for {@code SNAPPY_INVALID_INPUT}, and
 * {@code 2} for {@code SNAPPY_BUFFER_TOO_SMALL}. {@link Decompressor#close()}
 * returns immediately: each {@code decompress} call allocates its scratch in a
 * confined arena and releases that arena before it returns. {@link #build()} loads
 * the bundled {@code snappy} library the first time this module uses it. Supported
 * platforms and the required {@code --enable-native-access=nasumilu.snappy.compression}
 * flag are described on the {@code nasumilu.snappy.compression} module.
 *
 * @see SnappyOptions
 * @see Decompressor#with(Class)
 */
public final class SnappyDecompressOptions implements DecompressionOptions {

    private static final Logger log = Logger.getLogger(SnappyDecompressOptions.class.getName());

    private boolean validateBuffer = true;

    /**
     * Creates a builder that validates the compressed block before allocating
     * the output.
     */
    public SnappyDecompressOptions() {
    }

    /**
     * Enables or disables a full scan of the compressed block before the output
     * is allocated.
     *
     * <p>When {@code validateBuffer} is {@code true}, the builder default,
     * {@code decompress} calls {@code snappy_validate_compressed_buffer} first.
     * That scan takes time proportional to the compressed length and is usually
     * at least four times faster than decoding. A block that cannot be decoded
     * throws {@link IllegalArgumentException} before the output buffer is
     * allocated. When {@code validateBuffer} is {@code false}, {@code decompress}
     * reads the uncompressed length from the preamble and allocates that many
     * bytes, then decodes the body. A preamble can name a length up to
     * {@code 4294967295} bytes ({@code 2^32 - 1}). A block that fails to decode
     * still throws {@link IllegalArgumentException}, after that allocation.
     *
     * @param validateBuffer {@code true} to scan the block before allocating the
     *                       output, {@code false} to allocate from the preamble
     *                       length and then decode
     * @return this builder
     */
    public SnappyDecompressOptions validateBuffer(boolean validateBuffer) {
        this.validateBuffer = validateBuffer;
        return this;
    }

    /**
     * Returns a {@link Decompressor} that reads one raw Snappy block per
     * {@code decompress} call, using the validation policy stored here.
     *
     * <p>The decompressor copies that policy at this call. The first successful
     * call in this module loads the bundled native library.
     *
     * @return a Snappy decompressor for the current settings
     * @see #validateBuffer(boolean)
     */
    @Override
    public Decompressor build() {
        log.info(() -> String.format(
                "Building SnappyDecompressOptions with effective settings: validateBuffer=%s",
                validateBuffer));
        return new SnappyDecompressor(validateBuffer);
    }
}
