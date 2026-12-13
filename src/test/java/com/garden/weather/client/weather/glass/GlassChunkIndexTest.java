package com.garden.weather.client.weather.glass;

import org.junit.Rule;
import org.junit.Test;
import org.junit.rules.TemporaryFolder;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.BitSet;

import static org.junit.Assert.assertArrayEquals;
import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertSame;

public class GlassChunkIndexTest {
    @Rule
    public final TemporaryFolder folder = new TemporaryFolder();

    @Test
    public void indexesBothNibblePositionsAndTheFullWorldHeight() {
        byte[] low = new byte[4096];
        byte[] high = new byte[2048];
        low[0] = 20;
        low[1] = 20;
        high[0] = 0x31;
        low[4095] = 20;
        BitSet ids = new BitSet();
        ids.set(20);
        ids.set(0x114);
        BitSet positions = new BitSet();

        GlassChunkIndex.indexSection(positions, ids, 15, low, high);

        BitSet expected = new BitSet();
        expected.set(15 * 4096);
        expected.set(65535);
        assertEquals(expected, positions);
    }

    @Test
    public void readsAChunkAfterReopeningAndRejectsAnIncompleteWrite() throws Exception {
        Path path = folder.getRoot().toPath().resolve("dimension").resolve("-2.8.bin");
        byte[] fingerprint = new byte[32];
        fingerprint[4] = 42;
        BitSet positions = new BitSet();
        positions.set(0);
        positions.set(65535);
        GlassChunkIndex.write(path, new GlassChunkIndex.Index(fingerprint, positions));

        GlassChunkIndex.Index loaded = GlassChunkIndex.read(path);
        assertArrayEquals(fingerprint, loaded.fingerprint);
        assertEquals(positions, loaded.positions);

        byte[] bytes = Files.readAllBytes(path);
        Files.write(path, Arrays.copyOf(bytes, bytes.length - 1));
        assertNull(GlassChunkIndex.read(path));
    }

    @Test
    public void verificationReusesAnUnchangedIndexAndRebuildsAfterASectionEdit() {
        byte[][] sections = {new byte[4096], null, new byte[4096], new byte[2048]};
        BitSet ids = new BitSet();
        ids.set(20);
        ids.set(0x114);
        sections[0][31] = 20;
        sections[2][4] = 20;
        sections[3][2] = 1;
        GlassChunkIndex.Index cached = GlassChunkIndex.verify(sections, ids, null);
        assertSame(cached, GlassChunkIndex.verify(sections, ids, cached));

        sections[0][31] = 0;
        GlassChunkIndex.Index changed = GlassChunkIndex.verify(sections, ids, cached);
        BitSet expected = new BitSet();
        expected.set(4096 + 4);
        assertEquals(expected, changed.positions);
        assertEquals(2, cached.positions.cardinality());
    }
}
