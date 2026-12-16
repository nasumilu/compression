/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc.internal;

import io.nasumilu.compression.blosc.BloscDecompressOptions;
import io.nasumilu.compression.spi.DecompressionProvider;

public final class BloscDecompressionProvider implements DecompressionProvider<BloscDecompressOptions> {
    @Override
    public Class<BloscDecompressOptions> optionsType() {
        return BloscDecompressOptions.class;
    }

    @Override
    public BloscDecompressOptions newOptions() {
        return new BloscDecompressOptions();
    }
}
