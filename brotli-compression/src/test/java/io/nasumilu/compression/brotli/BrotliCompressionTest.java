package io.nasumilu.compression.brotli;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.tck.AbstractCompressionContractTest;
import org.jspecify.annotations.NullMarked;

import java.util.function.Consumer;

@NullMarked
public class BrotliCompressionTest extends AbstractCompressionContractTest {
    @Override
    protected Compressor createCompressor() {
        Consumer<BrotliOptions> options = opt -> opt.mode(BrotliMode.GENERIC);

        return Compressor.with(BrotliOptions.class, options);
    }

    @Override
    protected Decompressor createDecompressor() {
        return Decompressor.with(BrotliDecompressOptions.class).build();
    }
}
