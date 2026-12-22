package io.tanio.loadtest;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Map;

/** Blocking JSON calls with HttpURLConnection, which keeps the connections open between calls. */
final class Http {

    static final ObjectMapper JSON = new ObjectMapper();
    private static final int TIMEOUT_MS = 10_000;

    private Http() {
    }

    /** An answer that isn't 2xx. */
    static final class Failure extends Exception {
        final int status;
        /** error.code of the answer, or empty */
        final String code;

        Failure(int status, String code, String text) {
            super(status + " " + code + " " + text);
            this.status = status;
            this.code = code;
        }

        /** "503 PLAY_UNAVAILABLE", or "0 IOException" when there was no answer */
        String kind() {
            return status + " " + code;
        }
    }

    static JsonNode get(String url, Map<String, String> headers) throws Failure {
        return call("GET", url, headers, null);
    }

    static JsonNode post(String url, Map<String, String> headers, ObjectNode body) throws Failure {
        return call("POST", url, headers, body);
    }

    static ObjectNode object() {
        return JSON.createObjectNode();
    }

    private static JsonNode call(String method, String url, Map<String, String> headers, ObjectNode body) throws Failure {
        HttpURLConnection c = null;
        try {
            c = (HttpURLConnection) new URL(url).openConnection();
            c.setRequestMethod(method);
            c.setConnectTimeout(TIMEOUT_MS);
            c.setReadTimeout(TIMEOUT_MS);
            c.setRequestProperty("Accept", "application/json");
            for (Map.Entry<String, String> h : headers.entrySet()) {
                c.setRequestProperty(h.getKey(), h.getValue());
            }
            if (body != null) {
                byte[] bytes = JSON.writeValueAsBytes(body);
                c.setDoOutput(true);
                c.setRequestProperty("Content-Type", "application/json");
                try (OutputStream out = c.getOutputStream()) {
                    out.write(bytes);
                }
            }
            int status = c.getResponseCode();
            InputStream in = status >= 400 ? c.getErrorStream() : c.getInputStream();
            byte[] answer = in == null ? new byte[0] : readAll(in);
            JsonNode json = answer.length == 0 ? JSON.createObjectNode() : JSON.readTree(answer);
            if (status / 100 != 2) {
                throw new Failure(status, json.path("error").path("code").asText(""), json.path("error").path("message").asText(""));
            }
            return json;
        } catch (IOException e) {
            throw new Failure(0, e.getClass().getSimpleName(), String.valueOf(e.getMessage()));
        }
    }

    private static byte[] readAll(InputStream in) throws IOException {
        try (InputStream input = in) {
            ByteArrayOutputStream out = new ByteArrayOutputStream();
            byte[] buffer = new byte[4096];
            for (int n; (n = input.read(buffer)) > 0; ) {
                out.write(buffer, 0, n);
            }
            return out.toByteArray();
        }
    }
}
