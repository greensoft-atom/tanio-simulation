package io.tanio.gameserver.result;

import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.List;

/**
 * Sends results with HttpURLConnection to the first ranking-service that answers (tanio.ranking.url, comma-separated). It starts with
 * the one that answered last time.
 */
public final class HttpResultSender implements ResultSender {

    static final String PATH = "/internal/results";
    private static final int CONNECT_TIMEOUT_MS = 2000;
    private static final int READ_TIMEOUT_MS = 10_000;

    private final List<String> urls;
    private final String internalToken;
    private final ObjectMapper json;
    private int current;

    public HttpResultSender(List<String> urls, String internalToken, ObjectMapper json) {
        if (urls.isEmpty()) {
            throw new IllegalArgumentException("tanio.ranking.url is empty");
        }
        this.urls = urls;
        this.internalToken = internalToken;
        this.json = json;
    }

    @Override
    public Answer send(byte[] body) throws IOException, RejectedException {
        IOException last = null;
        for (int i = 0; i < urls.size(); i++) {
            int index = (current + i) % urls.size();
            try {
                Answer answer = post(urls.get(index), body);
                current = index;
                return answer;
            } catch (IOException e) {
                last = e;
            }
        }
        throw last;
    }

    /**
     * 400, 413 and 422 refuse the body itself, so another try or another instance can't help. Every other answer (401 and 403 for a
     * wrong token, 404 for a wrong url, 429, 5xx) is a problem of the setup or of the moment: the results wait.
     */
    private Answer post(String baseUrl, byte[] body) throws IOException, RejectedException {
        HttpURLConnection http = (HttpURLConnection) new URL(baseUrl + PATH).openConnection();
        try {
            http.setRequestMethod("POST");
            http.setConnectTimeout(CONNECT_TIMEOUT_MS);
            http.setReadTimeout(READ_TIMEOUT_MS);
            http.setDoOutput(true);
            http.setFixedLengthStreamingMode(body.length);
            http.setRequestProperty("Content-Type", "application/json");
            http.setRequestProperty("X-Internal-Token", internalToken);
            try (OutputStream out = http.getOutputStream()) {
                out.write(body);
            }
            int status = http.getResponseCode();
            if (status == 400 || status == 413 || status == 422) {
                throw new RejectedException(baseUrl + PATH + " answered " + status);
            }
            if (status != 200) {
                throw new IOException(baseUrl + PATH + " answered " + status);
            }
            try (InputStream in = http.getInputStream()) {
                return json.readValue(in, Answer.class);
            }
        } finally {
            http.disconnect();
        }
    }
}
