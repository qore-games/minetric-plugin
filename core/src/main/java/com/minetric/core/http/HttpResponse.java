package com.minetric.core.http;

import java.util.Collections;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;

/** A status, headers by lowercase name, a body. */
public final class HttpResponse {

    private final int status;
    private final Map<String, String> headers;
    private final byte[] body;

    public HttpResponse(int status, Map<String, String> headers, byte[] body) {
        this.status = status;
        Map<String, String> lower = new TreeMap<>();
        if (headers != null) for (Map.Entry<String, String> entry : headers.entrySet()) {
            if (entry.getKey() != null) lower.put(entry.getKey().toLowerCase(Locale.ROOT), entry.getValue());
        }
        this.headers = Collections.unmodifiableMap(lower);
        this.body = body == null ? new byte[0] : body;
    }

    public int status() { return status; }
    public byte[] body() { return body; }

    public String header(String name) {
        return headers.get(name.toLowerCase(Locale.ROOT));
    }
}
