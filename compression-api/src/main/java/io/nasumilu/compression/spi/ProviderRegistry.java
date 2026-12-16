/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.spi;

import io.nasumilu.compression.CompressionOptions;
import io.nasumilu.compression.DecompressionOptions;
import java.util.Map;
import java.util.ServiceLoader;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Lookup of compression and decompression providers by options class.
 *
 * <p>{@link io.nasumilu.compression.Compressor#with(Class)} and
 * {@link io.nasumilu.compression.Decompressor#with(Class)} call this registry.
 * Application code uses those methods. A codec test or a provider can call the
 * static methods here directly.
 *
 * <p>Both maps are filled once, when this class is initialized, from
 * {@link ServiceLoader#load(Class)}. The loader runs in this module, which
 * {@code uses} {@link CompressionProvider} and {@link DecompressionProvider}, so
 * it sees the {@code provides} clauses of modules in the resolved graph and the
 * {@code META-INF/services} entries of provider JARs on the classpath. This
 * module provides the gzip and zlib providers. A codec provider is visible when
 * its module is resolved or its JAR is on the classpath.
 * The finished maps are immutable. Providers discovered after this class has
 * initialized are not added.
 *
 * <p>Each map keeps one provider for each options class. When two providers report
 * the same class, the provider {@code ServiceLoader} returns last replaces the
 * earlier one. A provider that fails to instantiate fails initialization of this
 * class with {@link java.util.ServiceConfigurationError}.
 *
 * @see CompressionProvider
 * @see DecompressionProvider
 */
public final class ProviderRegistry {
    private static final Map<Class<?>, CompressionProvider<?>> COMPRESSORS = loadCompressors();
    private static final Map<Class<?>, DecompressionProvider<?>> DECOMPRESSORS = loadDecompressors();

    private ProviderRegistry() {
    }

    private static Map<Class<?>, CompressionProvider<?>> loadCompressors() {
        Map<Class<?>, CompressionProvider<?>> map = new ConcurrentHashMap<>();
        ServiceLoader.load(CompressionProvider.class)
                .forEach(p -> map.put(p.optionsType(), p));
        return Map.copyOf(map);
    }

    private static Map<Class<?>, DecompressionProvider<?>> loadDecompressors() {
        Map<Class<?>, DecompressionProvider<?>> map = new ConcurrentHashMap<>();
        ServiceLoader.load(DecompressionProvider.class)
                .forEach(p -> map.put(p.optionsType(), p));
        return Map.copyOf(map);
    }

    /**
     * Returns a new compression builder for {@code optionsType}.
     *
     * <p>The builder comes from {@link CompressionProvider#newOptions()} on the
     * provider registered for that class. It starts at the provider's defaults.
     *
     * @param optionsType the builder class that selects the provider
     * @param <O> the builder type
     * @return a new builder at the provider's defaults
     * @throws NullPointerException if {@code optionsType} is {@code null}
     * @throws IllegalArgumentException if no {@link CompressionProvider} is
     *         registered for {@code optionsType}. The message is
     *         {@code No CompressionProvider registered for } followed by
     *         {@link Class#getName()}.
     */
    @SuppressWarnings("unchecked")
    public static <O extends CompressionOptions> O createCompressorOptions(Class<O> optionsType) {
        CompressionProvider<O> provider = (CompressionProvider<O>) COMPRESSORS.get(optionsType);
        if (provider == null) {
            throw new IllegalArgumentException("No CompressionProvider registered for " + optionsType.getName());
        }
        return provider.newOptions();
    }

    /**
     * Returns a new decompression builder for {@code optionsType}.
     *
     * <p>The builder comes from {@link DecompressionProvider#newOptions()} on the
     * provider registered for that class. It starts at the provider's defaults.
     *
     * @param optionsType the builder class that selects the provider
     * @param <O> the builder type
     * @return a new builder at the provider's defaults
     * @throws NullPointerException if {@code optionsType} is {@code null}
     * @throws IllegalArgumentException if no {@link DecompressionProvider} is
     *         registered for {@code optionsType}. The message is
     *         {@code No DecompressionProvider registered for } followed by
     *         {@link Class#getName()}.
     */
    @SuppressWarnings("unchecked")
    public static <O extends DecompressionOptions> O createDecompressorOptions(Class<O> optionsType) {
        DecompressionProvider<O> provider = (DecompressionProvider<O>) DECOMPRESSORS.get(optionsType);
        if (provider == null) {
            throw new IllegalArgumentException("No DecompressionProvider registered for " + optionsType.getName());
        }
        return provider.newOptions();
    }
}
