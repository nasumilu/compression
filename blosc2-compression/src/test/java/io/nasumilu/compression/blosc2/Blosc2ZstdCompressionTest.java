package io.nasumilu.compression.blosc2;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.tck.AbstractCompressionContractTest;
import org.jspecify.annotations.NullMarked;

import java.util.function.Consumer;

@NullMarked
class Blosc2ZstdCompressionTest extends AbstractCompressionContractTest {


    @Override
    protected Compressor createCompressor() {
        Consumer<Blosc2Options> options = opt -> opt.useZstd()
                .level(5)
                .byteShuffle()
                .forInts();

        return Compressor.with(Blosc2Options.class, options);
    }

    @Override
    protected Decompressor createDecompressor() {
        return Decompressor.with(Blosc2DecompressOptions.class).build();
    }
}
