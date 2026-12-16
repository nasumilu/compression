/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.spi;

import io.nasumilu.compression.DecompressionOptions;
import io.nasumilu.compression.Decompressor;

/**
 * Service provider that supplies one {@link DecompressionOptions} builder.
 *
 * <p>A codec module declares the provider in its module descriptor:
 * <pre>{@code
 * provides io.nasumilu.compression.spi.DecompressionProvider
 *         with com.example.codec.internal.ExampleDecompressionProvider;
 * }</pre>
 *
 * <p>{@code nasumilu.compression} declares {@code uses} for this service.
 * {@link ProviderRegistry} loads the providers once, through
 * {@link java.util.ServiceLoader}, when the registry class is initialized.
 * {@link Decompressor#with(Class)} selects the provider whose {@link #optionsType()}
 * is the requested class and returns {@link #newOptions()}. This module provides
 * {@code GzipDecompressionProvider} for
 * {@link io.nasumilu.compression.gzip.GzipDecompressOptions} and
 * {@code ZlibDecompressionProvider} for
 * {@link io.nasumilu.compression.zlib.ZlibDecompressOptions}. Those classes live in
 * the unexported {@code internal} packages.
 *
 * <p>The registry keeps one provider for each options class. When two providers
 * report the same class, the provider {@code ServiceLoader} returns last replaces
 * the earlier one. A provider that fails to instantiate fails initialization of
 * {@link ProviderRegistry} with {@link java.util.ServiceConfigurationError}.
 *
 * @see CompressionProvider
 * @see Decompressor#with(Class)
 */
public interface DecompressionProvider<O extends DecompressionOptions> {

    /**
     * Returns the builder class {@link Decompressor#with(Class)} uses to select this
     * provider.
     *
     * <p>The class is the map key in {@link ProviderRegistry}. Each call returns the
     * same class.
     *
     * @return the options class, for example {@code GzipDecompressOptions.class}
     */
    Class<O> optionsType();

    /**
     * Returns a new builder at this format's defaults.
     *
     * <p>Each call returns a distinct builder. {@link Decompressor#with(Class)} passes
     * that builder to the caller. The builder's {@code build()} method constructs
     * the engine.
     *
     * @return a builder at the defaults for {@link #optionsType()}
     */
    O newOptions();
}
