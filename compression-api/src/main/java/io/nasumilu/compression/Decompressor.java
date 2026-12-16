/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression;

import io.nasumilu.compression.spi.ProviderRegistry;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.nio.ByteBuffer;
import java.nio.file.Path;

/**
 * Decompresses one buffer or one file per call.
 *
 * <p>Obtain an engine from {@link #with(Class)} and {@link DecompressionOptions#build()}.
 * There is no customizer overload. The options class selects the provider. This
 * module provides {@link io.nasumilu.compression.gzip.GzipDecompressOptions} and
 * {@link io.nasumilu.compression.zlib.ZlibDecompressOptions}. A codec module provides
 * its own options class when that module is resolved. A resolved graph that lacks a
 * provider for the requested class throws {@link IllegalArgumentException}.
 *
 * <pre>{@code
 * try (Decompressor decompressor = Decompressor.with(GzipDecompressOptions.class)
 *         .verifyChecksum(true)
 *         .build()) {
 *     byte[] restored = decompressor.decompress(compressed);
 * }
 * }</pre>
 *
 * <p>Each method reads one complete input and writes one finished result:
 * <ul>
 *   <li>{@link #decompress(byte[])} returns a new byte array.</li>
 *   <li>{@link #decompress(ByteBuffer)} reads the bytes from the buffer's position
 *       to its limit. A direct buffer's remaining bytes are read from that buffer.
 *       A heap buffer's remaining bytes are copied first. The method returns a new
 *       direct buffer, flipped and ready to read, and, on return, sets the input
 *       buffer's position to its limit.</li>
 *   <li>{@link #decompress(MemorySegment, Arena)} reads the whole segment and
 *       allocates the restored bytes in {@code outArena}. The returned segment stays
 *       valid while that arena is open. A segment longer than
 *       {@code Integer.MAX_VALUE} bytes fails in the gzip and zlib engines, which
 *       view the bytes through a {@link ByteBuffer}.</li>
 *   <li>{@link #decompress(Path, Path)} maps the source file from offset {@code 0}
 *       through its size, decompresses that mapping, and writes the destination,
 *       creating the file or truncating an existing one.</li>
 * </ul>
 *
 * <p>A {@code null} argument throws {@link NullPointerException}. A zero-length
 * compressed buffer decompresses to an empty result in the gzip and zlib engines.
 * A buffer those engines cannot decode throws {@link IllegalArgumentException}.
 * The gzip and zlib engines each hold one {@link java.util.zip.Inflater}, reset it
 * on every call, and are not safe for concurrent {@code decompress} calls. Their
 * {@link #close()} ends that inflater. A later {@code decompress} throws
 * {@link IllegalStateException}. Codec modules document their own context and the
 * exceptions they raise. The default {@link #close()} returns immediately, which
 * suits an engine that keeps no context between calls.
 *
 * @see DecompressionOptions
 * @see Compressor
 */
public interface Decompressor extends AutoCloseable {

    /**
     * Decompresses {@code compressedData} and returns a new byte array.
     *
     * @param compressedData the compressed bytes
     * @return the restored bytes
     * @throws NullPointerException if {@code compressedData} is {@code null}
     * @throws IllegalArgumentException if {@code compressedData} is not a stream
     *         this engine can decode
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected
     */
    byte[] decompress(byte[] compressedData);

    /**
     * Decompresses the bytes from {@code compressedData}'s position to its limit.
     *
     * <p>A direct buffer's remaining bytes are read from that buffer. A heap
     * buffer's remaining bytes are copied first. The returned buffer is direct,
     * with its position at {@code 0} and its limit at the restored length. On
     * return, {@code compressedData}'s position is its limit. A call that throws
     * leaves {@code compressedData}'s position unchanged.
     *
     * @param compressedData the compressed bytes, from its position to its limit
     * @return a direct buffer holding the restored bytes, ready to read
     * @throws NullPointerException if {@code compressedData} is {@code null}
     * @throws IllegalArgumentException if the remaining bytes are not a stream
     *         this engine can decode
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected
     */
    ByteBuffer decompress(ByteBuffer compressedData);

    /**
     * Decompresses the bytes in {@code compressedSrc} and allocates the result in
     * {@code outArena}.
     *
     * <p>The input is the whole segment, from offset {@code 0} through
     * {@code compressedSrc.byteSize()}. The returned segment is allocated in
     * {@code outArena} and its byte size is the restored length. It stays readable
     * while {@code outArena} is open. A confined {@code compressedSrc} or
     * {@code outArena} must be accessible on the calling thread.
     *
     * @param compressedSrc the compressed bytes
     * @param outArena the arena that receives the restored bytes
     * @return the restored bytes in {@code outArena}
     * @throws NullPointerException if {@code compressedSrc} or {@code outArena} is
     *         {@code null}
     * @throws IllegalArgumentException if {@code compressedSrc} is not a stream
     *         this engine can decode
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected, or if
     *         {@code compressedSrc} is longer than {@code Integer.MAX_VALUE} bytes
     *         and the engine views it through a {@link ByteBuffer}
     * @throws WrongThreadException if a confined {@code compressedSrc} or
     *         {@code outArena} is owned by another thread
     */
    MemorySegment decompress(MemorySegment compressedSrc, Arena outArena);

    /**
     * Decompresses the file {@code compressedSrc} into {@code dst}.
     *
     * <p>The source is mapped from offset {@code 0} through its size. {@code dst}
     * is opened for writing, created when absent, and truncated when it already
     * exists. Parent directories of {@code dst} are left as they are. A missing
     * parent fails the open.
     *
     * @param compressedSrc the file to decompress
     * @param dst the file that receives the restored bytes
     * @throws IOException if a path cannot be opened, mapped, or written
     * @throws NullPointerException if {@code compressedSrc} or {@code dst} is
     *         {@code null}
     * @throws IllegalArgumentException if the mapped file is not a stream this
     *         engine can decode
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected
     */
    void decompress(Path compressedSrc, Path dst) throws IOException;

    /**
     * Returns a builder for {@code optionsType} at that type's defaults.
     *
     * <p>The lookup is {@link io.nasumilu.compression.spi.ProviderRegistry}. The
     * registry is filled once, from {@link java.util.ServiceLoader}, when it is
     * initialized. Call the setters on the result, then
     * {@link DecompressionOptions#build()}, to create an engine.
     *
     * @param optionsType the builder class that selects the provider
     * @param <O> the builder type
     * @return a new builder at the provider's defaults
     * @throws NullPointerException if {@code optionsType} is {@code null}
     * @throws IllegalArgumentException if no provider is registered for
     *         {@code optionsType}
     */
    static <O extends DecompressionOptions> O with(Class<O> optionsType) {
        return ProviderRegistry.createDecompressorOptions(optionsType);
    }

    /**
     * Releases resources held by this engine.
     *
     * <p>The default method returns immediately. Gzip and zlib override it and end
     * the {@link java.util.zip.Inflater} held by the engine. A second call on those
     * engines returns immediately. A {@code decompress} call after that close throws
     * {@link IllegalStateException}. A cleaner also ends the inflater when this
     * method is skipped. Codec engines that hold a native context document their
     * own {@code close}.
     */
    @Override
    default void close() {}
}
