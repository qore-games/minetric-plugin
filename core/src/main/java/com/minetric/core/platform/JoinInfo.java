package com.minetric.core.platform;

/**
 * What a player's connection said when they joined: the address they typed (the handshake's host, raw: Minetric
 * normalizes it), their IP, whether they were authenticated, their client's brand.
 */
public final class JoinInfo {

    private final String host;
    private final String ip;
    private final Boolean authenticated;
    private final String client;

    /** @param authenticated null when unknown */
    public JoinInfo(String host, String ip, Boolean authenticated, String client) {
        this.host = host;
        this.ip = ip;
        this.authenticated = authenticated;
        this.client = client;
    }

    public String host() { return host; }
    public String ip() { return ip; }
    public Boolean authenticated() { return authenticated; }
    public String client() { return client; }

    /** {@code authenticated}, {@code offline} or {@code unknown}, as the API writes it. */
    public String auth() {
        return authenticated == null ? "unknown" : authenticated ? "authenticated" : "offline";
    }
}
