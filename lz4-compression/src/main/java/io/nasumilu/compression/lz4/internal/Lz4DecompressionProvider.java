/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.lz4.internal;

import io.nasumilu.compression.lz4.Lz4DecompressOptions;
import io.nasumilu.compression.spi.DecompressionProvider;

public final class Lz4DecompressionProvider implements DecompressionProvider<Lz4DecompressOptions> {
    @Override
    public Class<Lz4DecompressOptions> optionsType() {
        return Lz4DecompressOptions.class;
    }

    @Override
    public Lz4DecompressOptions newOptions() {
        return new Lz4DecompressOptions();
    }
}
