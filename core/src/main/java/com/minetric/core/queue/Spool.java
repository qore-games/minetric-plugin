package com.minetric.core.queue;

import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.minetric.core.event.Event;
import com.minetric.core.util.Files2;
import com.minetric.core.util.Json;

import java.io.IOException;
import java.nio.file.DirectoryStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Batches Minetric couldn't take, on disk ({@code plugins/Minetric/spool}), sent again oldest first: an outage, a
 * key being fixed, a restart in between lose nothing. One JSON file per batch, readable by the server's user only
 * (joins carry players' IP addresses), deleted once Minetric answered it, dropped after {@code keep-days}.
 */
public final class Spool {

    /** A batch read back, and its file to delete once sent. */
    public static final class Stored {
        public final Path file;
        public final String game;
        public final List<Event> events;

        Stored(Path file, String game, List<Event> events) {
            this.file = file;
            this.game = game;
            this.events = events;
        }
    }

    private final Path directory;
    private final Clock clock;
    private final AtomicLong sequence = new AtomicLong();

    public Spool(Path directory, Clock clock) {
        this.directory = directory;
        this.clock = clock;
    }

    public void save(String game, List<Event> events) throws IOException {
        if (events.isEmpty()) return;
        JsonObject batch = new JsonObject();
        batch.addProperty("game", game);
        batch.addProperty("saved_at", clock.instant().toString());
        JsonArray list = new JsonArray();
        for (Event event : events) list.add(event.toJson());
        batch.add("events", list);
        // The name sorts by when it was saved, then by order within the same millisecond
        String name = String.format("%016d-%06d.json", clock.millis(), sequence.incrementAndGet() % 1_000_000);
        Files2.writeAtomically(directory.resolve(name), Json.bytes(batch), true);
    }

    /** The stored batches' files, oldest first. */
    public List<Path> files() {
        if (!Files.isDirectory(directory)) return Collections.emptyList();
        List<Path> out = new ArrayList<>();
        try (DirectoryStream<Path> stream = Files.newDirectoryStream(directory, "*.json")) {
            for (Path file : stream) out.add(file);
        }
        catch (IOException error) {
            return Collections.emptyList();
        }
        Collections.sort(out);
        return out;
    }

    /** A stored batch, or null when its file can't be read as one (it is then moved aside, never sent). */
    public Stored read(Path file) {
        try {
            JsonObject batch = Json.object(Files.readAllBytes(file));
            JsonArray list = Json.array(batch, "events");
            if (batch == null || list == null) {
                quarantine(file);
                return null;
            }
            List<Event> events = new ArrayList<>();
            for (JsonElement item : list) {
                Event event = item.isJsonObject() ? Event.fromJson(item.getAsJsonObject()) : null;
                if (event != null) events.add(event);
            }
            String game = Json.string(batch, "game");
            return new Stored(file, game == null ? "" : game, events);
        }
        catch (IOException error) {
            return null;
        }
    }

    public void delete(Path file) {
        try {
            Files.deleteIfExists(file);
        }
        catch (IOException ignored) {
            // sent again next time: event ids make it harmless
        }
    }

    /** Deletes batches older than {@code keep}; returns how many events went with them. */
    public int expire(Duration keep) {
        long cutoff = clock.millis() - keep.toMillis();
        int dropped = 0;
        for (Path file : files()) {
            String name = file.getFileName().toString();
            long saved;
            try {
                saved = Long.parseLong(name.substring(0, name.indexOf('-')));
            }
            catch (RuntimeException error) {
                continue;
            }
            if (saved >= cutoff) break;
            Stored stored = read(file);
            dropped += stored == null ? 0 : stored.events.size();
            delete(file);
        }
        return dropped;
    }

    /** Events waiting on disk. */
    public int size() {
        int total = 0;
        for (Path file : files()) {
            Stored stored = read(file);
            if (stored != null) total += stored.events.size();
        }
        return total;
    }

    private void quarantine(Path file) {
        try {
            Files.move(file, file.resolveSibling(file.getFileName() + ".bad"));
        }
        catch (IOException ignored) {
            delete(file);
        }
    }
}
