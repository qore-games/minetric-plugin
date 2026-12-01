package com.minetric.core.http;

import java.io.IOException;
import java.util.Map;

/** One HTTP exchange: the protocol client's only way out, replaced in tests. */
public interface HttpTransport {

    /**
     * @param body null for none
     * @throws IOException when no answer came (DNS, connection, timeout)
     */
    HttpResponse send(String method, String url, Map<String, String> headers, byte[] body) throws IOException;
}
