package io.nasumilu.compression.brotli.internal;

import io.nasumilu.compression.brotli.BrotliOptions;
import io.nasumilu.compression.spi.CompressionProvider;

public final class BrotliCompressionProvider implements CompressionProvider<BrotliOptions> {
    @Override
    public Class<BrotliOptions> optionsType() {
        return BrotliOptions.class;
    }

    @Override
    public BrotliOptions newOptions() {
        return new BrotliOptions();
    }
}
