/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression;

/**
 * Fluent builder that constructs a {@link Decompressor}.
 *
 * <p>The type parameter is the concrete builder. Setter methods on an implementation
 * return that builder, and {@link #build()} reads the settings stored there.
 * {@link Decompressor#with(Class)} returns the builder registered for the class.
 * The decompression entry point has no customizer overload. Call the setters on
 * the returned builder, then call {@link #build()}.
 *
 * <p>{@code build()} captures the current settings in a new engine. Changing the
 * builder afterward leaves that engine as it was. A second {@code build()} returns
 * another engine from the settings stored at that later call. Builders in this
 * module are mutable and are not safe for concurrent use.
 *
 * <p>This module registers {@link io.nasumilu.compression.gzip.GzipDecompressOptions}
 * and {@link io.nasumilu.compression.zlib.ZlibDecompressOptions}. A codec module
 * registers its own implementation through
 * {@link io.nasumilu.compression.spi.DecompressionProvider}.
 *
 * @see Decompressor#with(Class)
 * @see io.nasumilu.compression.spi.DecompressionProvider
 */
@FunctionalInterface
public interface DecompressionOptions {
    /**
     * Returns a {@link Decompressor} for the settings stored in this builder.
     *
     * <p>The engine copies those settings at this call. The caller closes it with
     * try-with-resources. The {@linkplain Decompressor#close() default close} returns
     * immediately. An engine that holds a {@link java.util.zip.Inflater} or a native
     * context releases that state from its own {@code close}.
     *
     * @return a decompressor for the current settings
     */
    Decompressor build();
}