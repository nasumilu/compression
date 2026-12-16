/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.snappy;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.snappy.internal.SnappyCompressor;

/**
 * Builder for a Snappy {@link Compressor}.
 *
 * <p>{@link #build()} is the only method. The bundled encoder is Snappy 1.3.1 and
 * runs at compression level {@code 1}, the library default. It searches for
 * matches inside 64 KiB blocks. The builder has no quality, window, checksum, or
 * thread setting. Each {@code compress} call writes one raw Snappy block: a
 * little-endian varint of the uncompressed length, one to five bytes, followed by
 * literals and backreferences. The block carries no checksum.
 *
 * <pre>{@code
 * try (Compressor snappy = Compressor.with(SnappyOptions.class)
 *         .build()) {
 *     byte[] compressed = snappy.compress(data);
 * }
 * }</pre>
 *
 * <p>The optional Snappy framing format is a different layout. Its first chunk is
 * a stream identifier, and its data chunks carry checksums. This compressor writes
 * the raw block format. {@link SnappyDecompressOptions} reads that format.
 *
 * <p>{@link Compressor#with(Class) Compressor.with(SnappyOptions.class)} looks up
 * {@code SnappyCompressionProvider} and returns a builder.
 * {@link Compressor#with(Class, java.util.function.Consumer)
 * Compressor.with(SnappyOptions.class, customizer)} applies the customizer and then
 * calls {@link #build()}. {@code new SnappyOptions()} starts the same builder when
 * the caller already has this class.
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
 * Compressing a zero-length input writes a one-byte block whose value is the varint
 * {@code 0}. An uncompressed length above {@code 4294967295} bytes
 * ({@code 2^32 - 1}) cannot be stored in the preamble. {@code compress} then throws
 * {@link IllegalStateException}. Any other native compress failure throws
 * {@link IllegalStateException} and includes the Snappy status code:
 * {@code 0} is {@code SNAPPY_OK}, {@code 1} is {@code SNAPPY_INVALID_INPUT}, and
 * {@code 2} is {@code SNAPPY_BUFFER_TOO_SMALL}. {@link Compressor#close()} returns
 * immediately: each {@code compress} call allocates its scratch in a confined arena
 * and releases that arena before it returns. {@link #build()} loads the bundled
 * {@code snappy} library the first time this module uses it. Supported platforms and
 * the required {@code --enable-native-access=nasumilu.snappy.compression} flag are
 * described on the {@code nasumilu.snappy.compression} module.
 *
 * @see SnappyDecompressOptions
 * @see Compressor#with(Class)
 */
public final class SnappyOptions implements CompressionOptions {

    /**
     * Creates a builder. {@link #build()} supplies a compressor that writes one
     * raw Snappy block per {@code compress} call at compression level {@code 1}.
     */
    public SnappyOptions() {
    }

    /**
     * Returns a {@link Compressor} that writes one raw Snappy block per
     * {@code compress} call at Snappy compression level {@code 1}.
     *
     * <p>The first successful call in this module loads the bundled native library.
     *
     * @return a Snappy compressor
     */
    @Override
    public Compressor build() {
        return new SnappyCompressor();
    }
}
