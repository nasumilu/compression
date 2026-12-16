/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2.internal;

import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.blosc2.ffm.blosc2_dparams;
import io.nasumilu.compression.blosc2.ffm.blosc2_h;
import io.nasumilu.compression.spi.NativeLibraryLoader;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;

public final class Blosc2Decompressor implements Decompressor {
    private static final Cleaner CLEANER = Cleaner.create();

    static {
        NativeLibraryLoader.load(Blosc2Decompressor.class, "/native/blosc2", "blosc2", System::load);
    }

    private final MemorySegment dctx;
    private final Cleaner.Cleanable cleanable;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public Blosc2Decompressor(short threads) {
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment dparams = blosc2_dparams.allocate(scratch);
            blosc2_dparams.nthreads(dparams, threads);

            MemorySegment ptr = blosc2_h.blosc2_create_dctx(dparams);
            if (ptr.equals(MemorySegment.NULL)) {
                throw new OutOfMemoryError("Failed to allocate blosc2_context for decompression");
            }
            this.dctx = ptr;
            this.cleanable = CLEANER.register(this, () -> blosc2_h.blosc2_free_ctx(ptr));
        }
    }

    @Override
    public MemorySegment decompress(MemorySegment compressedSrc, Arena outArena) {
        ensureOpen();
        Objects.requireNonNull(compressedSrc, "compressedSrc must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = compressedSrc.byteSize();
        if (srcSize == 0) {
            return outArena.allocate(0);
        }

        int uncompressedSize;
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment nbytesPtr = scratch.allocate(ValueLayout.JAVA_INT);
            MemorySegment cbytesPtr = scratch.allocate(ValueLayout.JAVA_INT);
            MemorySegment blocksizePtr = scratch.allocate(ValueLayout.JAVA_INT);

            int sizesRc = blosc2_h.blosc2_cbuffer_sizes(compressedSrc, nbytesPtr, cbytesPtr, blocksizePtr);
            if (sizesRc < 0) {
                throw new IllegalArgumentException("Failed to read Blosc2 frame sizes (code " + sizesRc + ")");
            }
            uncompressedSize = nbytesPtr.get(ValueLayout.JAVA_INT, 0);
        }

        if (uncompressedSize < 0) {
            throw new IllegalStateException("Invalid uncompressed size in Blosc2 header: " + uncompressedSize);
        }

        MemorySegment dst = outArena.allocate(uncompressedSize);
        int written = blosc2_h.blosc2_decompress_ctx(dctx, compressedSrc, (int) srcSize, dst, uncompressedSize);
        if (written < 0) {
            throw new IllegalStateException("Blosc2 decompression failed with error code: " + written);
        }
        return dst.asSlice(0, written);
    }

    @Override
    public byte[] decompress(byte[] compressedData) {
        Objects.requireNonNull(compressedData, "compressedData must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src = scratch.allocateFrom(ValueLayout.JAVA_BYTE, compressedData);
            return decompress(src, scratch).toArray(ValueLayout.JAVA_BYTE);
        }
    }

    @Override
    public ByteBuffer decompress(ByteBuffer compressedData) {
        Objects.requireNonNull(compressedData, "compressedData must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src;
            if (compressedData.isDirect()) {
                src = MemorySegment.ofBuffer(compressedData);
            } else {
                ByteBuffer dup = compressedData.duplicate();
                src = scratch.allocate(dup.remaining());
                src.asByteBuffer().put(dup);
            }

            MemorySegment out = decompress(src, scratch);
            ByteBuffer result = ByteBuffer.allocateDirect((int) out.byteSize());
            result.put(out.asByteBuffer()).flip();

            compressedData.position(compressedData.limit());
            return result;
        }
    }

    @Override
    @SuppressWarnings("ResultOfMethodCallIgnored")
    public void decompress(Path compressedSrc, Path dstPath) throws IOException {
        Objects.requireNonNull(compressedSrc, "compressedSrc must not be null");
        Objects.requireNonNull(dstPath, "dstPath must not be null");

        try (FileChannel in = FileChannel.open(compressedSrc, StandardOpenOption.READ);
             FileChannel out = FileChannel.open(
                     dstPath,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.WRITE,
                     StandardOpenOption.TRUNCATE_EXISTING);
             Arena mapArena = Arena.ofConfined()) {

            MemorySegment src = in.map(FileChannel.MapMode.READ_ONLY, 0, in.size(), mapArena);
            MemorySegment decompressed = decompress(src, mapArena);
            ByteBuffer buf = decompressed.asByteBuffer();
            while (buf.hasRemaining()) {
                out.write(buf);
            }
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("Blosc2Decompressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
