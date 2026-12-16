/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.snappy.internal;

import io.nasumilu.compression.snappy.SnappyOptions;
import io.nasumilu.compression.spi.CompressionProvider;

public final class SnappyCompressionProvider implements CompressionProvider<SnappyOptions> {
    @Override
    public Class<SnappyOptions> optionsType() {
        return SnappyOptions.class;
    }

    @Override
    public SnappyOptions newOptions() {
        return new SnappyOptions();
    }
}
