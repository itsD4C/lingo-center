package com.lingo.web;

import com.lingo.exception.CapacityExceededException;
import com.lingo.exception.DuplicateIdException;
import com.lingo.exception.EntityNotFoundException;
import com.lingo.exception.ValidationException;
import com.sun.net.httpserver.Headers;
import com.sun.net.httpserver.HttpExchange;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.io.UnsupportedEncodingException;
import java.net.URI;
import java.net.URLDecoder;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Shared HTTP request/response utilities for UTF-8 JSON, binary uploads, query parsing, and error mapping.
 */
public final class HttpUtils {
    private HttpUtils() {
    }

    public static byte[] readRawBytes(HttpExchange exchange, int maxBytes) throws IOException {
        try (InputStream is = exchange.getRequestBody();
             ByteArrayOutputStream out = new ByteArrayOutputStream()) {
            byte[] buffer = new byte[8192];
            int total = 0;
            int read;
            while ((read = is.read(buffer)) != -1) {
                total += read;
                if (total > maxBytes) {
                    throw new ValidationException(
                            "Dung luong du lieu gui len vuot gioi han cho phep (" + (maxBytes / (1024 * 1024)) + " MB)."
                    );
                }
                out.write(buffer, 0, read);
            }
            return out.toByteArray();
        }
    }

    public static String readUtf8Body(HttpExchange exchange, int maxBytes) throws IOException {
        return new String(readRawBytes(exchange, maxBytes), StandardCharsets.UTF_8);
    }

    public static Map<String, String> parseQueryParams(URI uri) {
        String rawQuery = uri.getRawQuery();
        if (rawQuery == null || rawQuery.isEmpty()) {
            return Collections.emptyMap();
        }
        Map<String, String> params = new LinkedHashMap<>();
        String[] pairs = rawQuery.split("&");
        for (String pair : pairs) {
            if (pair.isEmpty()) {
                continue;
            }
            int eq = pair.indexOf('=');
            String key = eq >= 0 ? urlDecode(pair.substring(0, eq)) : urlDecode(pair);
            String value = eq >= 0 ? urlDecode(pair.substring(eq + 1)) : "";
            params.put(key, value);
        }
        return params;
    }

    public static String urlDecode(String encoded) {
        if (encoded == null) {
            return "";
        }
        try {
            return URLDecoder.decode(encoded, "UTF-8");
        } catch (UnsupportedEncodingException ex) {
            throw new IllegalStateException(ex);
        }
    }

    public static void sendJson(HttpExchange exchange, int statusCode, Object payload) throws IOException {
        byte[] bytes = JsonCodec.toJson(payload).getBytes(StandardCharsets.UTF_8);
        Headers headers = exchange.getResponseHeaders();
        headers.set("Content-Type", "application/json; charset=utf-8");
        headers.set("Cache-Control", "no-store");
        sendBytes(exchange, statusCode, bytes);
    }

    public static void sendBytes(HttpExchange exchange, int statusCode, byte[] bytes) throws IOException {
        exchange.sendResponseHeaders(statusCode, bytes.length);
        try (OutputStream os = exchange.getResponseBody()) {
            os.write(bytes);
        }
    }

    public static void sendEmpty(HttpExchange exchange, int statusCode) throws IOException {
        exchange.sendResponseHeaders(statusCode, -1);
        exchange.close();
    }

    public static void sendError(HttpExchange exchange, Throwable error) throws IOException {
        int status;
        if (error instanceof ValidationException || error instanceof IllegalArgumentException) {
            status = 400;
        } else if (error instanceof EntityNotFoundException) {
            status = 404;
        } else if (error instanceof DuplicateIdException || error instanceof CapacityExceededException) {
            status = 409;
        } else {
            status = 500;
        }
        String message = error.getMessage();
        if (message == null || message.trim().isEmpty()) {
            message = "Da xay ra loi khong xac dinh.";
        }
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("error", message);
        body.put("status", status);
        sendJson(exchange, status, body);
    }
}
