package io.nasumilu.compression.zstd;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.tck.AbstractCompressionContractTest;
import org.jspecify.annotations.NullMarked;

import java.util.function.Consumer;

@NullMarked
class ZstdCompressionTest extends AbstractCompressionContractTest {

    @Override
    protected Compressor createCompressor() {
        Consumer<ZstdOptions> options = opt -> opt.level(5).checksum(true);

        return Compressor.with(ZstdOptions.class, options);
    }

    @Override
    protected Decompressor createDecompressor() {
        return Decompressor.with(ZstdDecompressOptions.class).build();
    }
}
