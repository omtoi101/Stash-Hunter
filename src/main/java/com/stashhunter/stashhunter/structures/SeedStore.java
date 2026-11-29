package com.stashhunter.stashhunter.structures;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParseException;
import com.stashhunter.stashhunter.utils.AtomicFiles;
import com.stashhunter.stashhunter.utils.SlimeChunks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.io.IOException;
import java.io.OutputStreamWriter;
import java.io.Writer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.NoSuchFileException;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;
import java.util.OptionalLong;

/**
 * World seeds per server, saved in one JSON file. The seed never leaves the machine: it is not
 * logged, so no log line or exception message here may contain a seed value.
 */
public final class SeedStore {
    private static final Logger LOG = LoggerFactory.getLogger(SeedStore.class);
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().create();

    private static final class Entry {
        Long manual;
        Long seedCracker;
        boolean mismatch;

        boolean isEmpty() {
            return manual == null && seedCracker == null && !mismatch;
        }

        Long stored() {
            return manual != null ? manual : seedCracker;
        }
    }

    private final Path file;
    private final Map<String, Entry> entries = new LinkedHashMap<>();
    private boolean readFailed;

    private SeedStore(Path file) {
        this.file = file;
    }

    public static SeedStore load(Path file) {
        SeedStore store = new SeedStore(file);
        AtomicFiles.deleteLeftovers(file);
        try {
            String text = Files.readString(file, StandardCharsets.UTF_8);
            JsonElement root = GSON.fromJson(text, JsonElement.class);
            if (root == null || root.isJsonNull()) return store;
            for (Map.Entry<String, JsonElement> e : root.getAsJsonObject().entrySet()) {
                Entry entry = readEntry(e.getValue().getAsJsonObject());
                if (!entry.isEmpty()) store.entries.put(e.getKey(), entry);
            }
        } catch (NoSuchFileException e) {
            // no seeds saved yet
        } catch (CharacterCodingException | JsonParseException | IllegalStateException | ClassCastException | NumberFormatException e) {
            // The exception message is never printed: a parse error can quote file content.
            store.entries.clear();
            Path backup = file.resolveSibling(file.getFileName() + ".corrupt");
            try {
                Files.move(file, backup, StandardCopyOption.REPLACE_EXISTING);
                LOG.warn("Could not read seed file {}, moved it to {}", file, backup.getFileName());
            } catch (IOException moveFailure) {
                store.readFailed = true;
                LOG.warn("Could not read seed file {}; it will not be saved this session", file);
            }
        } catch (IOException e) {
            store.readFailed = true;
            LOG.warn("Could not read seed file {}; it will not be saved this session", file);
        }
        return store;
    }

    private static Entry readEntry(JsonObject json) {
        Entry entry = new Entry();
        entry.manual = readNumber(json, "manual");
        entry.seedCracker = readNumber(json, "seedcracker");
        entry.mismatch = json.has("mismatch") && json.get("mismatch").getAsBoolean();
        return entry;
    }

    private static Long readNumber(JsonObject json, String key) {
        if (!json.has(key) || json.get(key).isJsonNull()) return null;
        return Long.parseLong(json.get(key).getAsString());
    }

    public synchronized Optional<ResolvedSeed> resolve(String server, OptionalLong singleplayer) {
        Entry entry = entries.get(server);
        if (entry != null && entry.manual != null) return Optional.of(new ResolvedSeed(entry.manual, SeedSource.MANUAL));
        if (entry != null && entry.seedCracker != null) return Optional.of(new ResolvedSeed(entry.seedCracker, SeedSource.SEEDCRACKER));
        if (singleplayer.isPresent()) return Optional.of(new ResolvedSeed(singleplayer.getAsLong(), SeedSource.SINGLEPLAYER));
        return Optional.empty();
    }

    public synchronized void setManual(String server, long seed) {
        Entry entry = entries.computeIfAbsent(server, k -> new Entry());
        Long before = entry.stored();
        entry.manual = seed;
        afterSeedChange(entry, before);
    }

    public synchronized void setSeedCracker(String server, long seed) {
        Entry entry = entries.computeIfAbsent(server, k -> new Entry());
        Long before = entry.stored();
        entry.seedCracker = seed;
        afterSeedChange(entry, before);
    }

    // A different resolved seed makes the old placement verdict meaningless.
    private void afterSeedChange(Entry entry, Long before) {
        Long after = entry.stored();
        if (before == null || !before.equals(after)) entry.mismatch = false;
        save();
    }

    /** Removes the manual and the SeedCracker X seed and the mismatch flag; the singleplayer seed is not stored here. */
    public synchronized void clear(String server) {
        if (entries.remove(server) != null) save();
    }

    public synchronized boolean mismatch(String server) {
        Entry entry = entries.get(server);
        return entry != null && entry.mismatch;
    }

    public synchronized void setMismatch(String server, boolean value) {
        Entry entry = entries.get(server);
        if (entry == null) {
            if (!value) return;
            entry = new Entry();
            entries.put(server, entry);
        }
        if (entry.mismatch == value) return;
        entry.mismatch = value;
        if (entry.isEmpty()) entries.remove(server);
        save();
    }

    /** Takes over the seed of the old single global setting for this server, if it has none and the text is a seed. */
    public synchronized Optional<Long> migrateLegacy(String server, String legacyText) {
        Entry entry = entries.get(server);
        if (entry != null && entry.stored() != null) return Optional.empty();
        OptionalLong seed = SlimeChunks.parseSeed(legacyText);
        if (seed.isEmpty()) return Optional.empty();
        setManual(server, seed.getAsLong());
        return Optional.of(seed.getAsLong());
    }

    private void save() {
        if (readFailed) return;
        JsonObject root = new JsonObject();
        for (Map.Entry<String, Entry> e : entries.entrySet()) {
            JsonObject json = new JsonObject();
            if (e.getValue().manual != null) json.addProperty("manual", Long.toString(e.getValue().manual));
            if (e.getValue().seedCracker != null) json.addProperty("seedcracker", Long.toString(e.getValue().seedCracker));
            json.addProperty("mismatch", e.getValue().mismatch);
            root.add(e.getKey(), json);
        }
        try {
            AtomicFiles.write(file, out -> {
                Writer writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
                GSON.toJson(root, writer);
                writer.flush();
            });
        } catch (IOException e) {
            LOG.warn("Could not save seed file {}", file);
        }
    }
}
