package io.nasumilu.compression.blosc;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.tck.AbstractCompressionContractTest;
import org.jspecify.annotations.NullMarked;

import java.util.function.Consumer;

@NullMarked
class BloscCompressionTest extends AbstractCompressionContractTest {


    @Override
    protected Compressor createCompressor() {
        Consumer<BloscOptions> options = opt -> opt.useZstd()
                .level(5)
                .bitShuffle()
                .typeSize(4)
                .threads(2);

        return Compressor.with(BloscOptions.class, options);
    }

    @Override
    protected Decompressor createDecompressor() {
        return Decompressor.with(BloscDecompressOptions.class).build();
    }
}
