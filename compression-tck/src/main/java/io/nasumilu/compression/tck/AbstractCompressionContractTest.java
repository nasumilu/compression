/*
 * Copyright (c) 2026 Nasumilu, LCC
 * SPDX-License-Identifier: MIT
 */

package io.nasumilu.compression.tck;

import io.nasumilu.compression.Compressor;
import io.nasumilu.compression.Decompressor;
import org.jspecify.annotations.Nullable;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.lang.foreign.Arena;
import java.lang.foreign.MemorySegment;
import java.lang.foreign.ValueLayout;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.logging.Handler;
import java.util.logging.Level;
import java.util.logging.LogRecord;
import java.util.logging.Logger;

import static org.junit.jupiter.api.Assertions.*;

/**
 * Round-trip contract for one {@link Compressor} and {@link Decompressor} pair.
 *
 * <p>A concrete JUnit Jupiter test extends this class and implements
 * {@link #createCompressor()} and {@link #createDecompressor()}. Jupiter runs
 * the five inherited tests on that subclass. Each test calls both methods once,
 * closes the engines with try-with-resources, and checks that decompression
 * restores {@link #samplePayload()}.
 *
 * <p>Basic usage, with the codec's own options types in place of the names below:
 * <pre>{@code
 * class CodecCompressionTest extends AbstractCompressionContractTest {
 *
 *     @Override
 *     protected Compressor createCompressor() {
 *         return Compressor.with(CodecOptions.class)
 *                 .build();
 *     }
 *
 *     @Override
 *     protected Decompressor createDecompressor() {
 *         return Decompressor.with(CodecDecompressOptions.class).build();
 *     }
 * }
 * }</pre>
 *
 * <p>{@link Compressor#with(Class)} returns the codec's options builder, and
 * {@code build()} creates the engine.
 * {@link Compressor#with(Class, java.util.function.Consumer)} applies a customizer
 * and builds in one call. {@link Decompressor#with(Class)} returns the
 * decompression builder. The test run must resolve the codec module that
 * provides those options classes.
 *
 * <p>What each test checks:
 * <ul>
 *   <li>{@code roundTripByteArray} compresses a {@code byte[]}. The compressed
 *       array must be non-empty and shorter than the payload.</li>
 *   <li>{@code roundTripDirectByteBuffer} compresses a direct {@link ByteBuffer}
 *       filled with the payload. After {@code compress}, the input buffer's
 *       position equals its limit.</li>
 *   <li>{@code roundTripHeapByteBuffer} compresses a heap {@link ByteBuffer}
 *       that wraps the payload and checks the same position update.</li>
 *   <li>{@code roundTripOffHeapMemorySegment} copies the payload into an off-heap
 *       {@link MemorySegment} from {@link Arena#ofConfined()}. The compressed
 *       segment must be non-empty and shorter than the source segment.</li>
 *   <li>{@code roundTripFilePaths} writes the payload to {@code input.bin} in a
 *       temporary directory, compresses it to {@code compressed.bin}, and
 *       decompresses that file to {@code restored.bin}. The compressed file must
 *       be shorter than the source file.</li>
 * </ul>
 *
 * <p>Before each test the suite sets the {@code io.nasumilu.compression} logger
 * to {@link Level#ALL} and adds a handler that stores every {@link LogRecord}
 * published on that logger. After the test the suite removes the handler and
 * restores the previous level.
 *
 * @see Compressor
 * @see Decompressor
 */
public abstract class AbstractCompressionContractTest {

    private static final Logger COMPRESSION_LOGGER = Logger.getLogger("io.nasumilu.compression");

    private final List<LogRecord> logRecords = new CopyOnWriteArrayList<>();
    private @Nullable Handler testLogHandler;
    private Level previousLevel;

    /**
     * Returns the compressor for one test.
     *
     * <p>The suite calls this once inside try-with-resources at the start of
     * each test and closes the result when the test ends. Return an engine
     * whose settings are the configuration under test. The bytes it writes
     * must be readable by {@link #createDecompressor()}.
     *
     * @return a new compressor, closed by the suite after the test
     */
    protected abstract Compressor createCompressor();

    /**
     * Returns the decompressor for one test.
     *
     * <p>The suite calls this once inside try-with-resources at the start of
     * each test and closes the result when the test ends. The result must
     * restore the payload from the bytes written by {@link #createCompressor()}.
     *
     * @return a new decompressor, closed by the suite after the test
     */
    protected abstract Decompressor createDecompressor();

    /**
     * Sets {@code io.nasumilu.compression} to {@link Level#ALL} and records
     * every {@link LogRecord} published on that logger during the test.
     */
    @BeforeEach
    void attachLogCapture() {
        logRecords.clear();
        previousLevel = COMPRESSION_LOGGER.getLevel();
        COMPRESSION_LOGGER.setLevel(Level.ALL);

        testLogHandler = new Handler() {
            @Override
            public void publish(LogRecord record) {
                logRecords.add(record);
            }

            @Override
            public void flush() {}

            @Override
            public void close() {}
        };
        testLogHandler.setLevel(Level.ALL);
        COMPRESSION_LOGGER.addHandler(testLogHandler);
    }

    /**
     * Removes the test log handler and restores the previous level of
     * {@code io.nasumilu.compression}.
     */
    @AfterEach
    void detachLogCapture() {
        if (testLogHandler != null) {
            COMPRESSION_LOGGER.removeHandler(testLogHandler);
        }
        COMPRESSION_LOGGER.setLevel(previousLevel);
    }

    /**
     * Returns the payload used by every round trip in this suite.
     *
     * <p>The array is 65,536 bytes long and holds 16,384 big-endian {@code int}
     * values. A {@link java.util.Random} seeded with {@code 42} drives a walk
     * that starts at {@code 100000}. Each step adds {@code nextInt(33) - 16},
     * a delta from {@code -16} through {@code 16}.
     *
     * <p>A subclass may override this method. {@code roundTripByteArray} and
     * {@code roundTripOffHeapMemorySegment} require the compressed form to be
     * non-empty and shorter than the returned array. {@code roundTripFilePaths}
     * requires the compressed file to be shorter than the file written from
     * that array.
     *
     * @return the uncompressed sample, 65,536 bytes
     */
    protected byte[] samplePayload() {
        int count = 16_384;
        ByteBuffer buf = ByteBuffer.allocate(count * Integer.BYTES);
        var rng = new java.util.Random(42L);
        int value = 100_000;
        for (int i = 0; i < count; i++) {
            value += rng.nextInt(33) - 16;
            buf.putInt(value);
        }
        return buf.array();
    }

    /**
     * Compresses {@link #samplePayload()} to a byte array and decompresses it.
     *
     * <p>The compressed array must be non-empty and shorter than the payload.
     * The restored array must equal the payload.
     */
    @Test
    void roundTripByteArray() {
        byte[] original = samplePayload();

        try (Compressor compressor = createCompressor();
             Decompressor decompressor = createDecompressor()) {

            byte[] compressed = compressor.compress(original);
            assertTrue(compressed.length > 0 && compressed.length < original.length,
                    "Expected compressed output to be smaller than input");

            byte[] restored = decompressor.decompress(compressed);
            assertArrayEquals(original, restored);
        }
    }

    /**
     * Compresses a direct buffer that contains {@link #samplePayload()}.
     *
     * <p>After {@code compress}, the input buffer's position equals its limit.
     * The remaining bytes of the decompressed buffer equal the payload.
     */
    @Test
    void roundTripDirectByteBuffer() {
        byte[] original = samplePayload();

        try (Compressor compressor = createCompressor();
             Decompressor decompressor = createDecompressor()) {

            ByteBuffer directIn = ByteBuffer.allocateDirect(original.length);
            directIn.put(original).flip();

            ByteBuffer compressed = compressor.compress(directIn);
            assertEquals(directIn.limit(), directIn.position(), "Direct input buffer should be consumed");

            ByteBuffer restored = decompressor.decompress(compressed);
            byte[] out = new byte[restored.remaining()];
            restored.get(out);
            assertArrayEquals(original, out);
        }
    }

    /**
     * Compresses a heap buffer that wraps {@link #samplePayload()}.
     *
     * <p>After {@code compress}, the input buffer's position equals its limit.
     * The remaining bytes of the decompressed buffer equal the payload.
     */
    @Test
    void roundTripHeapByteBuffer() {
        byte[] original = samplePayload();

        try (Compressor compressor = createCompressor();
             Decompressor decompressor = createDecompressor()) {

            ByteBuffer heapIn = ByteBuffer.wrap(original);
            ByteBuffer compressed = compressor.compress(heapIn);
            assertEquals(heapIn.limit(), heapIn.position(), "Heap input buffer should be consumed");

            ByteBuffer restored = decompressor.decompress(compressed);
            byte[] out = new byte[restored.remaining()];
            restored.get(out);
            assertArrayEquals(original, out);
        }
    }

    /**
     * Compresses an off-heap copy of {@link #samplePayload()} in a confined arena.
     *
     * <p>The compressed segment must be non-empty and shorter than the source
     * segment. The restored segment must equal the payload.
     */
    @Test
    void roundTripOffHeapMemorySegment() {
        byte[] original = samplePayload();

        try (Arena arena = Arena.ofConfined();
             Compressor compressor = createCompressor();
             Decompressor decompressor = createDecompressor()) {

            MemorySegment src = arena.allocateFrom(ValueLayout.JAVA_BYTE, original);
            MemorySegment compressed = compressor.compress(src, arena);
            assertTrue(compressed.byteSize() > 0 && compressed.byteSize() < src.byteSize());

            MemorySegment restored = decompressor.decompress(compressed, arena);
            assertArrayEquals(original, restored.toArray(ValueLayout.JAVA_BYTE));
        }
    }

    /**
     * Compresses {@link #samplePayload()} through temporary files.
     *
     * <p>The source file is {@code input.bin}, the compressed file is
     * {@code compressed.bin}, and the restored file is {@code restored.bin}.
     * The compressed file must be shorter than the source file. The restored
     * file must equal the payload.
     *
     * @param tempDir directory created by JUnit for this test
     * @throws IOException when a file cannot be written or read
     */
    @Test
    void roundTripFilePaths(@TempDir Path tempDir) throws IOException {
        Path sourceFile = tempDir.resolve("input.bin");
        Path compressedFile = tempDir.resolve("compressed.bin");
        Path restoredFile = tempDir.resolve("restored.bin");

        byte[] original = samplePayload();
        Files.write(sourceFile, original);

        try (Compressor compressor = createCompressor();
             Decompressor decompressor = createDecompressor()) {

            compressor.compress(sourceFile, compressedFile);
            assertTrue(Files.size(compressedFile) < Files.size(sourceFile));

            decompressor.decompress(compressedFile, restoredFile);
            assertArrayEquals(original, Files.readAllBytes(restoredFile));
        }
    }
}
