/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression;

/**
 * Fluent builder that constructs a {@link Compressor}.
 *
 * <p>The type parameter is the concrete builder. Setter methods on an implementation
 * return that builder, and {@link #build()} reads the settings stored there.
 * {@link Compressor#with(Class)} returns the builder registered for the class.
 * {@link Compressor#with(Class, java.util.function.Consumer)} applies a customizer
 * and then calls {@link #build()}.
 *
 * <p>{@code build()} captures the current settings in a new engine. Changing the
 * builder afterward leaves that engine as it was. A second {@code build()} returns
 * another engine from the settings stored at that later call. Builders in this
 * module are mutable and are not safe for concurrent use.
 *
 * <p>This module registers {@link io.nasumilu.compression.gzip.GzipOptions} and
 * {@link io.nasumilu.compression.zlib.ZlibOptions}. A codec module registers its
 * own implementation through {@link io.nasumilu.compression.spi.CompressionProvider}.
 *
 * @see Compressor#with(Class)
 * @see io.nasumilu.compression.spi.CompressionProvider
 */
@FunctionalInterface
public interface CompressionOptions {

    /**
     * Returns a {@link Compressor} for the settings stored in this builder.
     *
     * <p>The engine copies those settings at this call. The caller closes it with
     * try-with-resources. The {@linkplain Compressor#close() default close} returns
     * immediately. An engine that holds a {@link java.util.zip.Deflater} or a native
     * context releases that state from its own {@code close}.
     *
     * @return a compressor for the current settings
     */
    Compressor build();
}
