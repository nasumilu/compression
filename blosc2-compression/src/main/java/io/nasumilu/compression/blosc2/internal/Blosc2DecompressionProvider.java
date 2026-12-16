/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2.internal;

import io.nasumilu.compression.blosc2.Blosc2DecompressOptions;
import io.nasumilu.compression.spi.DecompressionProvider;

public final class Blosc2DecompressionProvider implements DecompressionProvider<Blosc2DecompressOptions> {
    @Override
    public Class<Blosc2DecompressOptions> optionsType() {
        return Blosc2DecompressOptions.class;
    }

    @Override
    public Blosc2DecompressOptions newOptions() {
        return new Blosc2DecompressOptions();
    }
}
