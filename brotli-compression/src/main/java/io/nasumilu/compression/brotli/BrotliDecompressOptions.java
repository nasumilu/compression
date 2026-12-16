/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.brotli;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.brotli.internal.BrotliDecompressor;

/**
 * Builder for a Brotli {@link Decompressor}.
 *
 * <p>{@link #build()} is the only method. Brotli stores the LZ77 window size in the
 * stream header, and the decompressor reads that length from the header. The encoder
 * mode selected on {@link BrotliOptions} is already reflected in the bytes of the stream.
 * Streams written by {@link BrotliOptions} use a window of {@code 10} through {@code 24}
 * bits, which the bundled decoder accepts under its default parameters.
 *
 * <pre>{@code
 * try (Decompressor brotli = Decompressor.with(BrotliDecompressOptions.class)
 *         .build()) {
 *     byte[] restored = brotli.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>{@link Decompressor#with(Class) Decompressor.with(BrotliDecompressOptions.class)}
 * looks up {@code BrotliDecompressionProvider} and returns a builder.
 * {@code new BrotliDecompressOptions()} starts the same builder when the caller
 * already has this class.
 *
 * <p>The {@link Decompressor} from {@link #build()} reads one finished Brotli stream
 * per {@code decompress} call:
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
 * compressed buffer decompresses to an empty result. A truncated stream throws
 * {@link IllegalArgumentException}. Any other decoder failure throws
 * {@link IllegalArgumentException} and includes the text from
 * {@code BrotliDecoderErrorString}. If the decoder state cannot be allocated,
 * {@code decompress} throws {@link OutOfMemoryError}. {@link Decompressor#close()}
 * returns immediately: each {@code decompress} call creates a {@code BrotliDecoderState}
 * and destroys that state before it returns. {@link #build()} loads the bundled
 * {@code brotli} library the first time this module uses it. Supported platforms and
 * the required {@code --enable-native-access=nasumilu.brotli.compression} flag are
 * described on the {@code nasumilu.brotli.compression} module.
 *
 * @see BrotliOptions
 */
public final class BrotliDecompressOptions implements DecompressionOptions {

    /**
     * Creates a builder. {@link #build()} supplies a decompressor that takes the
     * window size from the stream header.
     */
    public BrotliDecompressOptions() {
    }

    /**
     * Returns a {@link Decompressor} that reads one finished Brotli stream per
     * {@code decompress} call.
     *
     * <p>The first successful call in this module loads the bundled native library.
     *
     * @return a Brotli decompressor
     */
    @Override
    public Decompressor build() {
        return new BrotliDecompressor();
    }
}
