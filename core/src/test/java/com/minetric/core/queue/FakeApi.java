package com.minetric.core.queue;

import com.google.gson.JsonObject;
import com.minetric.api.Marker;
import com.minetric.api.MarkerResult;
import com.minetric.core.event.Event;
import com.minetric.core.protocol.ApiClient;
import com.minetric.core.protocol.ApiException;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.List;

/** Minetric as the queue sees it: each batch recorded, answers scripted (an exception to throw, else a 202). */
final class FakeApi implements ApiClient {

    final List<List<Event>> batches = new ArrayList<>();
    final List<String> games = new ArrayList<>();
    final Deque<ApiException> failures = new ArrayDeque<>();
    /** Servers Minetric has no game for: their batches are refused ({@code unknown_game}) */
    final java.util.Set<String> unknownGames = new java.util.HashSet<>();
    List<Rejected> rejectNext = Collections.emptyList();
    int maxBatch = 500;

    @Override
    public int version() {
        return 1;
    }

    @Override
    public int maxBatch() {
        return maxBatch;
    }

    @Override
    public BatchResult sendEvents(String game, List<Event> events) throws ApiException {
        if (unknownGames.contains(game)) throw new ApiException("unknown_game", 404, "This business has no game \"" + game + "\".", 0);
        ApiException failure = failures.poll();
        if (failure != null) throw failure;
        batches.add(new ArrayList<>(events));
        games.add(game);
        List<Rejected> rejected = rejectNext;
        rejectNext = Collections.emptyList();
        return new BatchResult(events.size() - rejected.size(), 0, rejected);
    }

    int sent() {
        int total = 0;
        for (List<Event> batch : batches) total += batch.size();
        return total;
    }

    @Override
    public Feed partners(String game, String etag) {
        throw new UnsupportedOperationException();
    }

    @Override
    public JsonObject player(String game, String playerId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public JsonObject claim(String game, String playerId) {
        throw new UnsupportedOperationException();
    }

    @Override
    public MarkerResult marker(Marker marker, String game) {
        throw new UnsupportedOperationException();
    }
}
