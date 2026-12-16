/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.lz4.internal;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.lz4.ffm.LZ4F_frameInfo_t;
import io.nasumilu.compression.lz4.ffm.LZ4F_preferences_t;
import io.nasumilu.compression.lz4.ffm.lz4frame_h;
import io.nasumilu.compression.spi.NativeLibraryLoader;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;

public final class Lz4Compressor implements Compressor {
    static {
        NativeLibraryLoader.load(Lz4Compressor.class, "/native/lz4", "lz4", System::load);
    }

    private final int level;
    private final int contentChecksumFlag;
    private final int blockChecksumFlag;
    private final int blockModeFlag;
    private final int blockSizeId;

    public Lz4Compressor(
            int level,
            boolean contentChecksum,
            boolean blockChecksum,
            boolean independentBlocks,
            int blockSizeId) {
        this.level = level;
        this.contentChecksumFlag = contentChecksum ? 1 : 0;
        this.blockChecksumFlag = blockChecksum ? 1 : 0;
        this.blockModeFlag = independentBlocks ? 1 : 0; // 1 = LZ4F_blockIndependent, 0 = LZ4F_blockLinked
        this.blockSizeId = blockSizeId;
    }

    @Override
    public MemorySegment compress(MemorySegment src, Arena outArena) {
        Objects.requireNonNull(src, "src must not be null");
        Objects.requireNonNull(outArena, "outArena must not be null");

        long srcSize = src.byteSize();
        try (Arena scratch = Arena.ofConfined()) {
            MemorySegment prefs = LZ4F_preferences_t.allocate(scratch);
            LZ4F_preferences_t.compressionLevel(prefs, level);

            MemorySegment frameInfo = LZ4F_preferences_t.frameInfo(prefs);
            LZ4F_frameInfo_t.blockSizeID(frameInfo, blockSizeId);
            LZ4F_frameInfo_t.blockMode(frameInfo, blockModeFlag);
            LZ4F_frameInfo_t.contentChecksumFlag(frameInfo, contentChecksumFlag);
            LZ4F_frameInfo_t.blockChecksumFlag(frameInfo, blockChecksumFlag);
            LZ4F_frameInfo_t.contentSize(frameInfo, srcSize);

            long maxDstSize = lz4frame_h.LZ4F_compressFrameBound(srcSize, prefs);
            MemorySegment dst = outArena.allocate(maxDstSize);

            long written = lz4frame_h.LZ4F_compressFrame(dst, maxDstSize, src, srcSize, prefs);
            checkLz4F(written);

            return dst.asSlice(0, written);
        }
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

    static void checkLz4F(long code) {
        if (lz4frame_h.LZ4F_isError(code) != 0) {
            MemorySegment errPtr = lz4frame_h.LZ4F_getErrorName(code);
            String msg = errPtr.equals(MemorySegment.NULL) ? "Unknown error" : errPtr.reinterpret(256).getString(0);
            throw new IllegalArgumentException("LZ4F error: " + msg);
        }
    }
}

