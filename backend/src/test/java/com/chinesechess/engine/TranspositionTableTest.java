package com.chinesechess.engine;

import com.chinesechess.engine.config.SearchConfig;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class TranspositionTableTest {

    @Test
    void shouldProbeEntriesWithNonPowerOfTwoSize() {
        SearchConfig config = new SearchConfig();
        config.setTranspositionTableSize(1_000_000);

        TranspositionTable table = new TranspositionTable(config);
        long hash = 0x1234ABCD5678EF01L;
        table.store(hash, 6, TranspositionTable.EXACT, 88, 0x1122);

        TranspositionTable.TTEntry entry = table.probe(hash, 4);

        assertNotNull(entry);
        assertEquals(88, entry.score);
        assertEquals(0x1122, entry.bestMove);
    }

    @Test
    void newerAndMoreExactEntriesShouldReplaceExistingOnSameHash() {
        SearchConfig config = new SearchConfig();
        config.setTranspositionTableSize(1);

        TranspositionTable table = new TranspositionTable(config);
        long hash = 0x55AA55AA55AA55AAL;

        table.store(hash, 4, TranspositionTable.LOWER, 30, 0x1010);
        table.store(hash, 4, TranspositionTable.EXACT, 45, 0x2020);

        TranspositionTable.TTEntry entry = table.probe(hash, 4);

        assertNotNull(entry);
        assertEquals(45, entry.score);
        assertEquals(0x2020, entry.bestMove);
        assertEquals(TranspositionTable.EXACT, entry.flag);
    }

    @Test
    void newSearchShouldAllowReplacingOlderGenerationEntries() {
        SearchConfig config = new SearchConfig();
        config.setTranspositionTableSize(1);

        TranspositionTable table = new TranspositionTable(config);
        long oldHash = 0x01L;
        long newHash = 0x02L;

        table.store(oldHash, 6, TranspositionTable.EXACT, 20, 0x1111);
        table.newSearch();
        table.store(newHash, 4, TranspositionTable.UPPER, 10, 0x2222);

        TranspositionTable.TTEntry entry = table.probe(newHash, 4);

        assertNotNull(entry);
        assertEquals(newHash, entry.hash);
        assertEquals(10, entry.score);
        assertEquals(0x2222, entry.bestMove);
    }
}
