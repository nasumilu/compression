/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.gzip.internal;

import io.nasumilu.compression.Decompressor;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.lang.ref.Cleaner;
import java.nio.ByteBuffer;
import java.nio.ByteOrder;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.nio.file.StandardOpenOption;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.zip.CRC32;
import java.util.zip.DataFormatException;
import java.util.zip.Inflater;

public final class GzipDecompressor implements Decompressor {
    private static final Cleaner CLEANER = Cleaner.create();

    private static final int GZIP_MAGIC = 0x8b1f;
    private static final int FHCRC = 0x02;
    private static final int FEXTRA = 0x04;
    private static final int FNAME = 0x08;
    private static final int FCOMMENT = 0x10;

    private final Inflater inflater;
    private final Cleaner.Cleanable cleanable;
    private final boolean verifyChecksum;
    private final AtomicBoolean closed = new AtomicBoolean(false);

    public GzipDecompressor(boolean verifyChecksum) {
        this.verifyChecksum = verifyChecksum;
        Inflater inf = new Inflater(true);
        this.inflater = inf;
        this.cleanable = CLEANER.register(this, inf::end);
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
        if (srcSize < 18) {
            throw new IllegalArgumentException("Truncated GZIP stream (" + srcSize + " bytes)");
        }

        ByteBuffer inBuf = compressedSrc.asByteBuffer().order(ByteOrder.LITTLE_ENDIAN);

        // 1. Parse RFC 1952 header
        int magic = Short.toUnsignedInt(inBuf.getShort());
        if (magic != GZIP_MAGIC) {
            throw new IllegalArgumentException("Invalid GZIP magic header: 0x" + Integer.toHexString(magic));
        }
        int method = Byte.toUnsignedInt(inBuf.get());
        if (method != 8) {
            throw new IllegalArgumentException("Unsupported GZIP compression method: " + method);
        }
        int flags = Byte.toUnsignedInt(inBuf.get());
        inBuf.position(inBuf.position() + 6); // Skip MTIME (4), XFL (1), OS (1)

        if ((flags & FEXTRA) != 0) {
            if (inBuf.remaining() < 2) throw new IllegalArgumentException("Truncated GZIP FEXTRA field");
            int extraLen = Short.toUnsignedInt(inBuf.getShort());
            if (inBuf.remaining() < extraLen) throw new IllegalArgumentException("Truncated GZIP FEXTRA payload");
            inBuf.position(inBuf.position() + extraLen);
        }
        if ((flags & FNAME) != 0) {
            skipNullTerminated(inBuf);
        }
        if ((flags & FCOMMENT) != 0) {
            skipNullTerminated(inBuf);
        }
        if ((flags & FHCRC) != 0) {
            if (inBuf.remaining() < 2) throw new IllegalArgumentException("Truncated GZIP FHCRC field");
            inBuf.getShort();
        }

        if (inBuf.remaining() < 8) {
            throw new IllegalArgumentException("Missing 8-byte GZIP trailer");
        }

        // Leave the last 8 bytes for the trailer
        int trailerPos = inBuf.limit() - 8;
        ByteBuffer deflatePayload = inBuf.slice(inBuf.position(), trailerPos - inBuf.position());

        // Read expected ISIZE hint from trailer
        int expectedCrc = inBuf.getInt(trailerPos);
        int expectedISize = inBuf.getInt(trailerPos + 4);
        long initialCapacity = Math.max(65536L, Integer.toUnsignedLong(expectedISize));

        inflater.reset();
        inflater.setInput(deflatePayload);

        try (Arena scratch = Arena.ofConfined()) {
            long capacity = initialCapacity;
            MemorySegment workBuf = scratch.allocate(capacity);
            long totalWritten = 0;

            while (!inflater.finished()) {
                if (totalWritten == capacity) {
                    capacity *= 2;
                    MemorySegment expanded = scratch.allocate(capacity);
                    MemorySegment.copy(workBuf, 0, expanded, 0, totalWritten);
                    workBuf = expanded;
                }

                ByteBuffer outSlice = workBuf.asSlice(totalWritten, capacity - totalWritten).asByteBuffer();
                int inflated = inflater.inflate(outSlice);
                totalWritten += inflated;

                if (inflated == 0 && !inflater.finished()) {
                    if (inflater.needsInput()) {
                        throw new IllegalArgumentException("Truncated GZIP deflate stream");
                    }
                    if (inflater.needsDictionary()) {
                        throw new IllegalArgumentException("Unsupported preset dictionary in GZIP stream");
                    }
                }
            }

            if (verifyChecksum) {
                CRC32 crc = new CRC32();
                crc.update(workBuf.asSlice(0, totalWritten).asByteBuffer());
                if ((int) crc.getValue() != expectedCrc) {
                    throw new IllegalArgumentException("GZIP CRC32 checksum mismatch");
                }
                if ((int) totalWritten != expectedISize) {
                    throw new IllegalArgumentException("GZIP ISIZE length mismatch");
                }
            }

            MemorySegment result = outArena.allocate(totalWritten);
            MemorySegment.copy(workBuf, 0, result, 0, totalWritten);
            return result;
        } catch (DataFormatException e) {
            throw new IllegalArgumentException("Corrupted GZIP stream: " + e.getMessage(), e);
        }
    }

    private static void skipNullTerminated(ByteBuffer buf) {
        while (buf.hasRemaining()) {
            if (buf.get() == 0) return;
        }
        throw new IllegalArgumentException("Unterminated string in GZIP header");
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
            throw new IllegalStateException("GzipDecompressor has already been closed");
        }
    }

    @Override
    public void close() {
        if (closed.compareAndSet(false, true)) {
            cleanable.clean();
        }
    }
}
