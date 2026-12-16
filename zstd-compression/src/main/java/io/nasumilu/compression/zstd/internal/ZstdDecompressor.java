/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zstd.internal;

import io.nasumilu.compression.Decompressor;
import io.nasumilu.compression.spi.NativeLibraryLoader;
import io.nasumilu.compression.zstd.ffm.zstd_h;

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

public final class ZstdDecompressor implements Decompressor {
    private static final Cleaner CLEANER = Cleaner.create();

    static {
        NativeLibraryLoader.load(ZstdDecompressor.class, "/native/zstd", "zstd", System::load);
    }

    private final MemorySegment dctx;
    private final Cleaner.Cleanable cleanable;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public ZstdDecompressor(int maxWindowLog) {
        MemorySegment ptr = zstd_h.ZSTD_createDCtx();
        if (ptr.equals(MemorySegment.NULL)) {
            throw new OutOfMemoryError("Failed to allocate ZSTD_DCtx");
        }
        this.dctx = ptr;
        this.cleanable = CLEANER.register(this, () -> zstd_h.ZSTD_freeDCtx(ptr));

        try {
            if (maxWindowLog > 0) {
                checkZstd(zstd_h.ZSTD_DCtx_setParameter(dctx, zstd_h.ZSTD_d_windowLogMax(), maxWindowLog));
            }
        } catch (RuntimeException e) {
            close();
            throw e;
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

        long contentSize = zstd_h.ZSTD_getFrameContentSize(compressedSrc, srcSize);
        if (contentSize == zstd_h.ZSTD_CONTENTSIZE_ERROR()) {
            throw new IllegalArgumentException("Invalid or corrupted Zstd frame");
        }
        if (contentSize == zstd_h.ZSTD_CONTENTSIZE_UNKNOWN()) {
            throw new IllegalArgumentException(
                    "Zstd frame does not include uncompressed content size; streaming decompression required");
        }

        MemorySegment dst = outArena.allocate(contentSize);
        long written = zstd_h.ZSTD_decompressDCtx(dctx, dst, contentSize, compressedSrc, srcSize);
        checkZstd(written);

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

    private static void checkZstd(long code) {
        if (zstd_h.ZSTD_isError(code) != 0) {
            MemorySegment errPtr = zstd_h.ZSTD_getErrorName(code);
            String msg = errPtr.equals(MemorySegment.NULL) ? "Unknown error" : errPtr.reinterpret(256).getString(0);
            throw new IllegalArgumentException("Zstd error: " + msg);
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("ZstdDecompressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
