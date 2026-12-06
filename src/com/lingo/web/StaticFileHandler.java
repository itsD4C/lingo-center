package com.lingo.web;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpHandler;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;

/**
 * Serves static SPA files from the web/ directory while blocking path-traversal attempts.
 */
public class StaticFileHandler implements HttpHandler {
    private final Path webRoot;

    public StaticFileHandler(Path webDir) {
        this.webRoot = webDir.toAbsolutePath().normalize();
    }

    @Override
    public void handle(HttpExchange exchange) throws IOException {
        String method = exchange.getRequestMethod().toUpperCase(Locale.ROOT);
        if (!"GET".equals(method) && !"HEAD".equals(method)) {
            HttpUtils.sendBytes(exchange, 405, "Method Not Allowed".getBytes(StandardCharsets.UTF_8));
            return;
        }

        String rawPath = exchange.getRequestURI().getPath();
        if (rawPath == null || rawPath.isEmpty() || "/".equals(rawPath)) {
            rawPath = "/index.html";
        }
        String relative = rawPath.startsWith("/") ? rawPath.substring(1) : rawPath;
        if (relative.contains("..")) {
            HttpUtils.sendBytes(exchange, 403, "Forbidden".getBytes(StandardCharsets.UTF_8));
            return;
        }

        Path resolved = webRoot.resolve(relative).normalize();
        if (!resolved.startsWith(webRoot)) {
            HttpUtils.sendBytes(exchange, 403, "Forbidden".getBytes(StandardCharsets.UTF_8));
            return;
        }
        if (!Files.exists(resolved) || Files.isDirectory(resolved)) {
            HttpUtils.sendBytes(exchange, 404, "Not Found".getBytes(StandardCharsets.UTF_8));
            return;
        }

        byte[] bytes = Files.readAllBytes(resolved);
        exchange.getResponseHeaders().set("Content-Type", detectContentType(resolved.getFileName().toString()));
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        if ("HEAD".equals(method)) {
            exchange.sendResponseHeaders(200, bytes.length);
            exchange.close();
        } else {
            HttpUtils.sendBytes(exchange, 200, bytes);
        }
    }

    private static String detectContentType(String fileName) {
        String lower = fileName.toLowerCase(Locale.ROOT);
        if (lower.endsWith(".html")) {
            return "text/html; charset=utf-8";
        }
        if (lower.endsWith(".css")) {
            return "text/css; charset=utf-8";
        }
        if (lower.endsWith(".js")) {
            return "application/javascript; charset=utf-8";
        }
        if (lower.endsWith(".json")) {
            return "application/json; charset=utf-8";
        }
        if (lower.endsWith(".svg")) {
            return "image/svg+xml";
        }
        if (lower.endsWith(".png")) {
            return "image/png";
        }
        return "application/octet-stream";
    }
}
