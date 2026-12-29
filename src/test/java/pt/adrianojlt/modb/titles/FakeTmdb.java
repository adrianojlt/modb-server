package pt.adrianojlt.modb.titles;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpHandler;
import com.sun.net.httpserver.HttpServer;

/** Local HTTP server that stands in for TMDB and keeps the URIs it was asked for. */
final class FakeTmdb {

    private static final String BASE_PATH = "/3";

    private final HttpServer server;
    private final ExecutorService executor = Executors.newCachedThreadPool();
    private final List<URI> requests = new CopyOnWriteArrayList<>();
    private volatile HttpHandler handler;

    FakeTmdb() {
        try {
            server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }

        server.setExecutor(executor);
        server.createContext("/", exchange -> {
            requests.add(exchange.getRequestURI());
            handler.handle(exchange);
        });
        server.start();
    }

    String address() {
        return "127.0.0.1:" + server.getAddress().getPort();
    }

    String baseUrl() {
        return "http://" + address() + BASE_PATH;
    }

    void reset() {
        requests.clear();
        answer(200, "{}");
    }

    void answer(int status, String body) {
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);

        answerWith(exchange -> {
            exchange.getResponseHeaders().add("Content-Type", "application/json;charset=utf-8");
            exchange.sendResponseHeaders(status, bytes.length == 0 ? -1 : bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
    }

    void answerWith(HttpHandler newHandler) {
        handler = newHandler;
    }

    int requestCount() {
        return requests.size();
    }

    List<URI> requests() {
        return List.copyOf(requests);
    }

    /** Path of the only request received, without the base path. */
    String requestedPath() {
        return onlyRequest().getPath().substring(BASE_PATH.length());
    }

    /** Decoded value of a query parameter of the only request received, or null when it was not sent. */
    String requestedParameter(String name) {
        for (String parameter : onlyRequest().getRawQuery().split("&")) {
            String[] parts = parameter.split("=", 2);

            if (parts[0].equals(name)) {
                return URLDecoder.decode(parts[1], StandardCharsets.UTF_8);
            }
        }

        return null;
    }

    void stop() {
        server.stop(0);
        executor.shutdownNow();
    }

    private URI onlyRequest() {
        if (requests.size() != 1) {
            throw new AssertionError("Expected one request to TMDB but got " + requests.size());
        }

        return requests.getFirst();
    }
}
