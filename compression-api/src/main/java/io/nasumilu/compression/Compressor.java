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
import java.util.Objects;
import java.util.function.Consumer;

/**
 * Compresses one buffer or one file per call.
 *
 * <p>Obtain an engine from {@link #with(Class)} and {@link CompressionOptions#build()},
 * or from {@link #with(Class, Consumer)}, which applies a customizer and builds.
 * The options class selects the provider. This module provides
 * {@link io.nasumilu.compression.gzip.GzipOptions} and
 * {@link io.nasumilu.compression.zlib.ZlibOptions}. A codec module provides its own
 * options class when that module is resolved. A resolved graph that lacks a provider
 * for the requested class throws {@link IllegalArgumentException}.
 *
 * <pre>{@code
 * try (Compressor compressor = Compressor.with(GzipOptions.class)
 *         .level(6)
 *         .build()) {
 *     byte[] compressed = compressor.compress(raw);
 * }
 * }</pre>
 *
 * <p>Each method reads one complete input and writes one finished result:
 * <ul>
 *   <li>{@link #compress(byte[])} returns a new byte array.</li>
 *   <li>{@link #compress(ByteBuffer)} reads the bytes from the buffer's position to
 *       its limit. A direct buffer's remaining bytes are read from that buffer. A
 *       heap buffer's remaining bytes are copied first. The method returns a new
 *       direct buffer, flipped and ready to read, and, on return, sets the input
 *       buffer's position to its limit.</li>
 *   <li>{@link #compress(MemorySegment, Arena)} reads the whole segment and allocates
 *       the compressed bytes in {@code outArena}. The returned segment stays valid
 *       while that arena is open. A segment longer than {@code Integer.MAX_VALUE}
 *       bytes fails in the gzip and zlib engines, which view the bytes through a
 *       {@link ByteBuffer}.</li>
 *   <li>{@link #compress(Path, Path)} maps the source file from offset {@code 0}
 *       through its size, compresses that mapping, and writes the destination,
 *       creating the file or truncating an existing one.</li>
 * </ul>
 *
 * <p>A {@code null} argument throws {@link NullPointerException}. The gzip and zlib
 * engines each hold one {@link java.util.zip.Deflater}, reset it on every call, and
 * are not safe for concurrent {@code compress} calls. Their {@link #close()} ends
 * that deflater. A later {@code compress} throws {@link IllegalStateException}.
 * Codec modules document their own context and the exceptions they raise. The
 * default {@link #close()} returns immediately, which suits an engine that keeps
 * no context between calls.
 *
 * @see CompressionOptions
 * @see Decompressor
 */
public interface Compressor extends AutoCloseable {

    /**
     * Compresses {@code data} and returns a new byte array.
     *
     * @param data the uncompressed bytes
     * @return the compressed bytes
     * @throws NullPointerException if {@code data} is {@code null}
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected
     */
    byte[] compress(byte[] data);

    /**
     * Compresses the bytes from {@code data}'s position to its limit.
     *
     * <p>A direct buffer's remaining bytes are read from that buffer. A heap
     * buffer's remaining bytes are copied first. The returned buffer is direct,
     * with its position at {@code 0} and its limit at the compressed length. On
     * return, {@code data}'s position is its limit. A call that throws leaves
     * {@code data}'s position unchanged.
     *
     * @param data the uncompressed bytes, from its position to its limit
     * @return a direct buffer holding the compressed bytes, ready to read
     * @throws NullPointerException if {@code data} is {@code null}
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected
     */
    ByteBuffer compress(ByteBuffer data);

    /**
     * Compresses the bytes in {@code src} and allocates the result in {@code outArena}.
     *
     * <p>The input is the whole segment, from offset {@code 0} through
     * {@code src.byteSize()}. The returned segment is allocated in {@code outArena}
     * and its byte size is the compressed length. It stays readable while
     * {@code outArena} is open. A confined {@code src} or {@code outArena} must be
     * accessible on the calling thread.
     *
     * @param src the uncompressed bytes
     * @param outArena the arena that receives the compressed bytes
     * @return the compressed bytes in {@code outArena}
     * @throws NullPointerException if {@code src} or {@code outArena} is {@code null}
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected, or if {@code src} is
     *         longer than {@code Integer.MAX_VALUE} bytes and the engine views it
     *         through a {@link ByteBuffer}
     * @throws WrongThreadException if a confined {@code src} or {@code outArena} is
     *         owned by another thread
     */
    MemorySegment compress(MemorySegment src, Arena outArena);

    /**
     * Compresses the file {@code src} into {@code dst}.
     *
     * <p>The source is mapped from offset {@code 0} through its size. {@code dst}
     * is opened for writing, created when absent, and truncated when it already
     * exists. Parent directories of {@code dst} are left as they are. A missing
     * parent fails the open.
     *
     * @param src the file to compress
     * @param dst the file that receives the compressed bytes
     * @throws IOException if a path cannot be opened, mapped, or written
     * @throws NullPointerException if {@code src} or {@code dst} is {@code null}
     * @throws IllegalStateException if this engine released its state from
     *         {@link #close()} and a later call is rejected
     */
    void compress(Path src, Path dst) throws IOException;

    /**
     * Returns a builder for {@code optionsType} at that type's defaults.
     *
     * <p>The lookup is {@link io.nasumilu.compression.spi.ProviderRegistry}. The
     * registry is filled once, from {@link java.util.ServiceLoader}, when it is
     * initialized. Call {@link CompressionOptions#build()} on the result to create
     * an engine.
     *
     * @param optionsType the builder class that selects the provider
     * @param <O> the builder type
     * @return a new builder at the provider's defaults
     * @throws NullPointerException if {@code optionsType} is {@code null}
     * @throws IllegalArgumentException if no provider is registered for
     *         {@code optionsType}
     */
    static <O extends CompressionOptions> O with(Class<O> optionsType) {
        return ProviderRegistry.createCompressorOptions(optionsType);
    }

    /**
     * Builds a compressor for {@code optionsType} after applying {@code customizer}.
     *
     * <p>The customizer receives a builder at the provider's defaults. This method
     * then calls {@link CompressionOptions#build()}. An exception from the
     * customizer propagates and no engine is returned.
     *
     * <pre>{@code
     * try (Compressor compressor = Compressor.with(ZlibOptions.class, options -> options
     *         .level(9)
     *         .strategy(ZlibStrategy.HUFFMAN_ONLY)
     *         .nowrap(false))) {
     *     byte[] compressed = compressor.compress(raw);
     * }
     * }</pre>
     *
     * @param optionsType the builder class that selects the provider
     * @param customizer the configuration applied before {@code build()}
     * @param <O> the builder type
     * @return the engine from the customized builder
     * @throws NullPointerException if {@code optionsType} or {@code customizer} is
     *         {@code null}
     * @throws IllegalArgumentException if no provider is registered for
     *         {@code optionsType}
     */
    static <O extends CompressionOptions> Compressor with(Class<O> optionsType, Consumer<? super O> customizer) {
        Objects.requireNonNull(customizer, "customizer must not be null");
        O options = with(optionsType);
        customizer.accept(options);
        return options.build();
    }

    /**
     * Releases resources held by this engine.
     *
     * <p>The default method returns immediately. Gzip and zlib override it and end
     * the {@link java.util.zip.Deflater} held by the engine. A second call on those
     * engines returns immediately. A {@code compress} call after that close throws
     * {@link IllegalStateException}. A cleaner also ends the deflater when this
     * method is skipped. Codec engines that hold a native context document their
     * own {@code close}.
     */
    @Override
    default void close() {}
}
