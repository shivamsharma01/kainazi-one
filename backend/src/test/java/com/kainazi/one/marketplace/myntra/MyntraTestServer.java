package com.kainazi.one.marketplace.myntra;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Function;

/** JDK-HttpServer based fake Myntra. Records every request and answers from per-route handlers. */
final class MyntraTestServer implements AutoCloseable {

    record Recorded(String method, String path, String query, Map<String, String> headers, String body) {
        String header(String name) {
            return headers.get(name.toLowerCase());
        }
    }

    record Reply(int status, String contentType, byte[] body) {
        static Reply json(int status, String json) {
            return new Reply(status, "application/json", json.getBytes(StandardCharsets.UTF_8));
        }

        static Reply bytes(int status, String contentType, byte[] body) {
            return new Reply(status, contentType, body);
        }
    }

    private final HttpServer server;
    private final List<Recorded> requests = new CopyOnWriteArrayList<>();
    private final Map<String, Function<Recorded, Reply>> routes = new ConcurrentHashMap<>();

    MyntraTestServer() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException ex) {
            throw new IllegalStateException(ex);
        }
        server.createContext("/", this::handle);
        server.setExecutor(java.util.concurrent.Executors.newFixedThreadPool(8));
        server.start();
    }

    String baseUrl() {
        return "http://127.0.0.1:" + server.getAddress().getPort();
    }

    /** Route key: "METHOD /path" (no query string). */
    MyntraTestServer on(String route, Function<Recorded, Reply> handler) {
        routes.put(route, handler);
        return this;
    }

    MyntraTestServer on(String route, int status, String json) {
        return on(route, r -> Reply.json(status, json));
    }

    List<Recorded> requests() {
        return List.copyOf(requests);
    }

    List<Recorded> requestsTo(String method, String path) {
        List<Recorded> matches = new ArrayList<>();
        for (Recorded recorded : requests) {
            if (recorded.method().equals(method) && recorded.path().equals(path)) {
                matches.add(recorded);
            }
        }
        return matches;
    }

    void reset() {
        requests.clear();
    }

    private void handle(HttpExchange exchange) throws IOException {
        byte[] bodyBytes = exchange.getRequestBody().readAllBytes();
        Map<String, String> headers = new TreeMap<>();
        exchange.getRequestHeaders().forEach((k, v) -> headers.put(k.toLowerCase(), v.get(0)));
        Recorded recorded = new Recorded(
                exchange.getRequestMethod(),
                exchange.getRequestURI().getPath(),
                exchange.getRequestURI().getQuery(),
                headers,
                new String(bodyBytes, StandardCharsets.UTF_8));
        requests.add(recorded);
        Function<Recorded, Reply> handler = routes.get(recorded.method() + " " + recorded.path());
        Reply reply = handler == null ? Reply.json(404, "{\"error\":\"no route\"}") : handler.apply(recorded);
        exchange.getResponseHeaders().add("Content-Type", reply.contentType());
        if (reply.body().length == 0) {
            exchange.sendResponseHeaders(reply.status(), -1);
        } else {
            exchange.sendResponseHeaders(reply.status(), reply.body().length);
            exchange.getResponseBody().write(reply.body());
        }
        exchange.close();
    }

    @Override
    public void close() {
        server.stop(0);
    }
}
