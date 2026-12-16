/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.blosc.internal;

import io.nasumilu.compression.blosc.BloscOptions;
import io.nasumilu.compression.spi.CompressionProvider;

public final class BloscCompressionProvider implements CompressionProvider<BloscOptions> {
    @Override
    public Class<BloscOptions> optionsType() {
        return BloscOptions.class;
    }

    @Override
    public BloscOptions newOptions() {
        return new BloscOptions();
    }
}
