/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */
package io.nasumilu.compression.blosc2.internal;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.blosc2.ffm.blosc2_cparams;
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

public final class Blosc2Compressor implements Compressor {
    private static final Cleaner CLEANER = Cleaner.create();

    static {
        NativeLibraryLoader.load(Blosc2Compressor.class, "/native/blosc2", "blosc2", System::load);
    }

    private static final long MAX_INPUT_SIZE = Integer.MAX_VALUE - blosc2_h.BLOSC2_MAX_OVERHEAD();

    private final MemorySegment cctx;
    private final Cleaner.Cleanable cleanable;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public Blosc2Compressor(int level, byte shuffleCode, int typeSize, byte codecCode, int blockSize, short threads) {
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment cparams = blosc2_cparams.allocate(scratch);
            blosc2_cparams.compcode(cparams, codecCode);
            blosc2_cparams.clevel(cparams, (byte) level);
            blosc2_cparams.typesize(cparams, typeSize);
            blosc2_cparams.nthreads(cparams, threads);
            blosc2_cparams.blocksize(cparams, blockSize);
            // Primary shuffle filter is stored at index 5 (BLOSC2_MAX_FILTERS - 1)
            blosc2_cparams.filters(cparams, 5, shuffleCode);

            MemorySegment ptr = blosc2_h.blosc2_create_cctx(cparams);
            if (ptr.equals(MemorySegment.NULL)) {
                throw new OutOfMemoryError("Failed to allocate blosc2_context for compression");
            }
            this.cctx = ptr;
            this.cleanable = CLEANER.register(this, () -> blosc2_h.blosc2_free_ctx(ptr));
        }
    }

    @Override
    public MemorySegment compress(MemorySegment src, Arena outArena) {
        ensureOpen();
        Objects.requireNonNull(src, "src must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = src.byteSize();
        if (srcSize > MAX_INPUT_SIZE) {
            throw new IllegalArgumentException(
                    "Blosc2 single-chunk max input size exceeded: " + srcSize + " > " + MAX_INPUT_SIZE);
        }

        int maxDstSize = (int) (srcSize + blosc2_h.BLOSC2_MAX_OVERHEAD());
        MemorySegment dst = outArena.allocate(maxDstSize);

        int written = blosc2_h.blosc2_compress_ctx(cctx, src, (int) srcSize, dst, maxDstSize);
        if (written < 0) {
            throw new IllegalStateException("Blosc2 compression failed with error code: " + written);
        }
        if (written == 0 && srcSize > 0) {
            throw new IllegalStateException("Blosc2 output buffer too small (" + maxDstSize + " bytes)");
        }
        return dst.asSlice(0, written);
    }

    @Override
    public byte[] compress(byte[] data) {
        Objects.requireNonNull(data, "data must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src = scratch.allocateFrom(ValueLayout.JAVA_BYTE, data);
            return compress(src, scratch).toArray(ValueLayout.JAVA_BYTE);
        }
    }

    @Override
    public ByteBuffer compress(ByteBuffer data) {
        Objects.requireNonNull(data, "data must not be null");
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment src;
            if (data.isDirect()) {
                src = MemorySegment.ofBuffer(data);
            } else {
                ByteBuffer dup = data.duplicate();
                src = scratch.allocate(dup.remaining());
                src.asByteBuffer().put(dup);
            }

            MemorySegment out = compress(src, scratch);
            ByteBuffer result = ByteBuffer.allocateDirect((int) out.byteSize());
            result.put(out.asByteBuffer()).flip();

            data.position(data.limit());
            return result;
        }
    }

    @Override
    @SuppressWarnings("ResultOfMethodCallIgnored")
    public void compress(Path srcPath, Path dstPath) throws IOException {
        Objects.requireNonNull(srcPath, "srcPath must not be null");
        Objects.requireNonNull(dstPath, "dstPath must not be null");

        try (FileChannel in = FileChannel.open(srcPath, StandardOpenOption.READ);
             FileChannel out = FileChannel.open(
                     dstPath,
                     StandardOpenOption.CREATE,
                     StandardOpenOption.WRITE,
                     StandardOpenOption.TRUNCATE_EXISTING);
             Arena mapArena = Arena.ofConfined()) {

            long size = in.size();
            if (size > MAX_INPUT_SIZE) {
                throw new IllegalArgumentException(
                        "File exceeds Blosc2 single-chunk size (" + MAX_INPUT_SIZE + " bytes): " + size);
            }

            MemorySegment src = in.map(FileChannel.MapMode.READ_ONLY, 0, size, mapArena);
            MemorySegment compressed = compress(src, mapArena);
            ByteBuffer buf = compressed.asByteBuffer();
            while (buf.hasRemaining()) {
                out.write(buf);
            }
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("Blosc2Compressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
