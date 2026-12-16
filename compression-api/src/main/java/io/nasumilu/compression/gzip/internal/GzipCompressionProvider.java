/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.gzip.internal;

import io.nasumilu.compression.gzip.GzipOptions;
import io.nasumilu.compression.spi.CompressionProvider;

public final class GzipCompressionProvider implements CompressionProvider<GzipOptions> {
    @Override
    public Class<GzipOptions> optionsType() {
        return GzipOptions.class;
    }

    @Override
    public GzipOptions newOptions() {
        return new GzipOptions();
    }
}

