package com.stashhunter.stashhunter.structures;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.OptionalLong;

import static org.junit.jupiter.api.Assertions.*;

class SeedStoreTest {
    @TempDir Path dir;

    private Path file() {
        return dir.resolve("seeds.json");
    }

    @Test
    void resolvedSeedDoesNotPrintTheSeed() {
        String text = new ResolvedSeed(-4172144997902289642L, SeedSource.MANUAL).toString();
        assertFalse(text.contains("4172144997902289642"), text);
        assertEquals("ResolvedSeed[source=manual]", text);
    }

    @Test
    void manualBeatsSeedCrackerBeatsSingleplayer() {
        SeedStore store = SeedStore.load(file());
        assertEquals(new ResolvedSeed(7, SeedSource.SINGLEPLAYER), store.resolve("s", OptionalLong.of(7)).orElseThrow());
        store.setSeedCracker("s", 2);
        assertEquals(new ResolvedSeed(2, SeedSource.SEEDCRACKER), store.resolve("s", OptionalLong.of(7)).orElseThrow());
        store.setManual("s", 1);
        assertEquals(new ResolvedSeed(1, SeedSource.MANUAL), store.resolve("s", OptionalLong.of(7)).orElseThrow());
    }

    @Test
    void labels() {
        assertEquals("manual", SeedSource.MANUAL.label());
        assertEquals("SeedCracker X", SeedSource.SEEDCRACKER.label());
        assertEquals("singleplayer", SeedSource.SINGLEPLAYER.label());
    }

    @Test
    void serversAreSeparate() {
        SeedStore store = SeedStore.load(file());
        store.setManual("a", 1);
        assertTrue(store.resolve("b", OptionalLong.empty()).isEmpty());
    }

    @Test
    void survivesReload() {
        SeedStore.load(file()).setSeedCracker("s", -99);
        ResolvedSeed seed = SeedStore.load(file()).resolve("s", OptionalLong.empty()).orElseThrow();
        assertEquals(new ResolvedSeed(-99, SeedSource.SEEDCRACKER), seed);
    }

    @Test
    void clearRemovesStoredSeedsButNotSingleplayer() {
        SeedStore store = SeedStore.load(file());
        store.setManual("s", 1);
        store.setSeedCracker("s", 2);
        store.setMismatch("s", true);
        store.clear("s");
        assertEquals(new ResolvedSeed(7, SeedSource.SINGLEPLAYER), store.resolve("s", OptionalLong.of(7)).orElseThrow());
        assertTrue(store.resolve("s", OptionalLong.empty()).isEmpty());
        assertFalse(store.mismatch("s"));
        assertTrue(SeedStore.load(file()).resolve("s", OptionalLong.empty()).isEmpty());
    }

    @Test
    void newSeedResetsMismatch() {
        SeedStore store = SeedStore.load(file());
        store.setManual("s", 1);
        store.setMismatch("s", true);
        store.setManual("s", 2);
        assertFalse(store.mismatch("s"));
    }

    @Test
    void sameSeedKeepsMismatch() {
        SeedStore store = SeedStore.load(file());
        store.setSeedCracker("s", 1);
        store.setMismatch("s", true);
        store.setSeedCracker("s", 1);
        assertTrue(store.mismatch("s"));
        assertTrue(SeedStore.load(file()).mismatch("s"));
    }

    @Test
    void corruptFileLoadsEmptyAndIsKept() throws IOException {
        Files.writeString(file(), "{nope");
        SeedStore store = SeedStore.load(file());
        assertTrue(store.resolve("s", OptionalLong.empty()).isEmpty());
        assertTrue(Files.exists(dir.resolve("seeds.json.corrupt")));
    }

    @Test
    void nonUtf8FileIsMovedAsideAndSavingWorks() throws IOException {
        Files.writeString(file(), "{\"a\": {\"manual\": \"5\"}}", java.nio.charset.StandardCharsets.UTF_16);
        SeedStore store = SeedStore.load(file());
        assertTrue(store.resolve("a", OptionalLong.empty()).isEmpty());
        assertTrue(Files.exists(dir.resolve("seeds.json.corrupt")));
        store.setManual("a", 9);
        assertEquals(9, SeedStore.load(file()).resolve("a", OptionalLong.empty()).orElseThrow().seed());
    }

    @Test
    void legacySeedGoesToTheFirstServerOnly() {
        SeedStore store = SeedStore.load(file());
        assertEquals(Optional.of(123L), store.migrateLegacy("a", "123"));
        assertEquals(new ResolvedSeed(123, SeedSource.MANUAL), store.resolve("a", OptionalLong.empty()).orElseThrow());
        assertTrue(store.resolve("b", OptionalLong.empty()).isEmpty());
    }

    @Test
    void legacySeedDoesNotOverwrite() {
        SeedStore store = SeedStore.load(file());
        store.setManual("a", 5);
        assertTrue(store.migrateLegacy("a", "123").isEmpty());
        assertEquals(5, store.resolve("a", OptionalLong.empty()).orElseThrow().seed());
        assertTrue(store.migrateLegacy("c", "  ").isEmpty());
    }

    @Test
    void negativeAndTextSeedsParseLikeCreateWorld() {
        SeedStore store = SeedStore.load(file());
        assertEquals(Optional.of(-4530634556500121041L), store.migrateLegacy("a", "-4530634556500121041"));
        assertEquals(Optional.of((long) "abc".hashCode()), store.migrateLegacy("b", "abc"));
    }
}
