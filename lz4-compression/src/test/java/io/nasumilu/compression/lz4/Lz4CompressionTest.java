package io.nasumilu.compression.lz4;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.tck.AbstractCompressionContractTest;
import org.jspecify.annotations.NullMarked;

import java.util.function.Consumer;

@NullMarked
class Lz4CompressionTest extends AbstractCompressionContractTest {


    @Override
    protected Compressor createCompressor() {
        Consumer<Lz4Options> options = opt -> opt.level(6)
                .checksum(true)
                .blockChecksum(true);

        return Compressor.with(Lz4Options.class, options);
    }

    @Override
    protected Decompressor createDecompressor() {
        return Decompressor.with(Lz4DecompressOptions.class).build();
    }
}
