/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.zstd.internal;

import io.nasumilu.compression.Compressor;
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

public final class ZstdCompressor implements Compressor {
    private static final Cleaner CLEANER = Cleaner.create();

    static {
        NativeLibraryLoader.load(ZstdCompressor.class, "/native/zstd", "zstd", System::load);
    }

    private final MemorySegment cctx;
    private final Cleaner.Cleanable cleanable;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public ZstdCompressor(int level, boolean checksum, int workers, boolean ldm, int windowLog) {
        int minLevel = zstd_h.ZSTD_minCLevel();
        int maxLevel = zstd_h.ZSTD_maxCLevel();
        if (level < minLevel || level > maxLevel) {
            throw new IllegalArgumentException(
                    "Zstd level must be between " + minLevel + " and " + maxLevel + ": " + level);
        }

        MemorySegment ptr = zstd_h.ZSTD_createCCtx();
        if (ptr.equals(MemorySegment.NULL)) {
            throw new OutOfMemoryError("Failed to allocate ZSTD_CCtx");
        }
        this.cctx = ptr;
        this.cleanable = CLEANER.register(this, () -> zstd_h.ZSTD_freeCCtx(ptr));

        try {
            checkZstd(zstd_h.ZSTD_CCtx_setParameter(cctx, zstd_h.ZSTD_c_compressionLevel(), level));
            checkZstd(zstd_h.ZSTD_CCtx_setParameter(cctx, zstd_h.ZSTD_c_checksumFlag(), checksum ? 1 : 0));
            checkZstd(zstd_h.ZSTD_CCtx_setParameter(cctx, zstd_h.ZSTD_c_nbWorkers(), workers));
            checkZstd(zstd_h.ZSTD_CCtx_setParameter(cctx, zstd_h.ZSTD_c_enableLongDistanceMatching(), ldm ? 1 : 0));
            if (windowLog > 0) {
                checkZstd(zstd_h.ZSTD_CCtx_setParameter(cctx, zstd_h.ZSTD_c_windowLog(), windowLog));
            }
        } catch (RuntimeException e) {
            close();
            throw e;
        }
    }

    @Override
    public MemorySegment compress(MemorySegment src, Arena outArena) {
        ensureOpen();
        Objects.requireNonNull(src, "src must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = src.byteSize();
        long maxDstSize = zstd_h.ZSTD_compressBound(srcSize);
        checkZstd(maxDstSize);

        MemorySegment dst = outArena.allocate(maxDstSize);
        long written = zstd_h.ZSTD_compress2(cctx, dst, maxDstSize, src, srcSize);
        checkZstd(written);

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

            MemorySegment src = in.map(FileChannel.MapMode.READ_ONLY, 0, in.size(), mapArena);
            MemorySegment compressed = compress(src, mapArena);
            ByteBuffer buf = compressed.asByteBuffer();
            while (buf.hasRemaining()) {
                out.write(buf);
            }
        }
    }

    private static void checkZstd(long code) {
        if (zstd_h.ZSTD_isError(code) != 0) {
            MemorySegment errPtr = zstd_h.ZSTD_getErrorName(code);
            String msg = errPtr.equals(MemorySegment.NULL) ? "Unknown error" : errPtr.reinterpret(256).getString(0);
            throw new IllegalStateException("Zstd error: " + msg);
        }
    }

    private void ensureOpen() {
        if (closed.get()) {
            throw new IllegalStateException("ZstdCompressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
