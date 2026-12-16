package io.nasumilu.compression.snappy;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.tck.AbstractCompressionContractTest;
import org.jspecify.annotations.NullMarked;

@NullMarked
class SnappyCompressionTest extends AbstractCompressionContractTest {

    @Override
    protected Compressor createCompressor() {
        return Compressor.with(SnappyOptions.class).build();
    }

    @Override
    protected Decompressor createDecompressor() {
        return Decompressor.with(SnappyDecompressOptions.class).build();
    }

}
