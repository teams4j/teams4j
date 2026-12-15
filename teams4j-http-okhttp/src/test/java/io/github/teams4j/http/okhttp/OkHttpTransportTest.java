package io.github.teams4j.http.okhttp;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.ServerSocket;
import java.net.Socket;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import okhttp3.OkHttpClient;
import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.Test;

import io.github.teams4j.http.HttpExchange;
import io.github.teams4j.http.HttpTransport;
import io.github.teams4j.http.ResponseTooLargeException;

class OkHttpTransportTest {

    private static final OkHttpClient CLIENT = new OkHttpClient();

    @AfterAll
    static void shutDown() {
        CLIENT.dispatcher().executorService().shutdown();
        CLIENT.connectionPool().evictAll();
    }

    @Test
    void sendsTheRequestAsGivenAndReadsTheAnswer() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<List<String>> seen = CompletableFuture.supplyAsync(
                    () -> serve(server, "HTTP/1.1 201 Created\r\nX-Trace: t1\r\nContent-Length: 2\r\n\r\nok"));

            HttpExchange.Response response = OkHttpTransport.of(CLIENT)
                    .send(new HttpExchange.Request(
                            "POST",
                            uri(server, "/v3/conversations"),
                            Map.of("Content-Type", "application/json", "Authorization", "Bearer t"),
                            "{\"text\":\"héllo\"}",
                            Duration.ofSeconds(5)))
                    .get(10, TimeUnit.SECONDS);

            assertThat(response.statusCode()).isEqualTo(201);
            assertThat(response.body()).isEqualTo("ok");
            assertThat(response.header("X-Trace")).contains("t1");
            List<String> request = seen.get(10, TimeUnit.SECONDS);
            assertThat(request.get(0)).isEqualTo("POST /v3/conversations HTTP/1.1");
            assertThat(request).contains("Content-Type: application/json", "Authorization: Bearer t");
            assertThat(request.get(request.size() - 1)).isEqualTo("{\"text\":\"héllo\"}");
        }
    }

    @Test
    void aPostWithoutABodySendsAnEmptyOne() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<List<String>> seen =
                    CompletableFuture.supplyAsync(() -> serve(server, "HTTP/1.1 200 OK\r\nContent-Length: 0\r\n\r\n"));

            HttpExchange.Response response = OkHttpTransport.of(CLIENT)
                    .send(new HttpExchange.Request("POST", uri(server, "/x"), Map.of(), null, Duration.ofSeconds(5)))
                    .get(10, TimeUnit.SECONDS);

            assertThat(response.statusCode()).isEqualTo(200);
            assertThat(response.body()).isEmpty();
            assertThat(seen.get(10, TimeUnit.SECONDS)).contains("Content-Length: 0");
        }
    }

    @Test
    void aRedirectIsReturnedNotFollowed() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<List<String>> seen = CompletableFuture.supplyAsync(() -> serve(
                    server,
                    "HTTP/1.1 307 Temporary Redirect\r\nLocation: http://127.0.0.1:1/\r\nContent-Length: 0\r\n\r\n"));

            HttpExchange.Response response = OkHttpTransport.of(CLIENT)
                    .send(new HttpExchange.Request("POST", uri(server, "/x"), Map.of(), "{}", Duration.ofSeconds(5)))
                    .get(10, TimeUnit.SECONDS);

            assertThat(response.statusCode()).isEqualTo(307);
            seen.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void aResponseBodyOverTheLimitFailsTheExchange() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<List<String>> seen = CompletableFuture.supplyAsync(
                    () -> serve(server, "HTTP/1.1 200 OK\r\nContent-Length: 4096\r\n\r\n" + "x".repeat(4096)));

            CompletableFuture<HttpExchange.Response> sent = OkHttpTransport.of(CLIENT, 1024)
                    .send(new HttpExchange.Request("GET", uri(server, "/big"), Map.of(), null, Duration.ofSeconds(5)));

            assertThatThrownBy(() -> sent.get(10, TimeUnit.SECONDS))
                    .hasCauseInstanceOf(ResponseTooLargeException.class)
                    .hasMessageContaining("longer than 1024 bytes");
            seen.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void theRequestTimeoutBoundsTheWholeCall() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<Void> headSent = new CompletableFuture<>();
            CompletableFuture<Void> hungUp = CompletableFuture.runAsync(() -> stall(server, headSent));

            CompletableFuture<HttpExchange.Response> sent = OkHttpTransport.of(CLIENT)
                    .send(new HttpExchange.Request(
                            "GET", uri(server, "/slow"), Map.of(), null, Duration.ofMillis(300)));

            assertThatThrownBy(() -> sent.get(10, TimeUnit.SECONDS)).hasCauseInstanceOf(IOException.class);
            hungUp.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void cancellingTheResultEndsTheCall() throws Exception {
        try (ServerSocket server = new ServerSocket(0)) {
            CompletableFuture<Void> headSent = new CompletableFuture<>();
            CompletableFuture<Void> hungUp = CompletableFuture.runAsync(() -> stall(server, headSent));
            CompletableFuture<HttpExchange.Response> sent = OkHttpTransport.of(CLIENT)
                    .send(new HttpExchange.Request(
                            "GET", uri(server, "/slow"), Map.of(), null, Duration.ofSeconds(60)));

            headSent.get(10, TimeUnit.SECONDS);
            sent.cancel(true);

            hungUp.get(10, TimeUnit.SECONDS);
        }
    }

    @Test
    void aUriOkHttpCannotSendToFailsWithoutBeingQuoted() {
        CompletableFuture<HttpExchange.Response> sent = OkHttpTransport.of(CLIENT)
                .send(new HttpExchange.Request(
                        "POST", URI.create("ftp://example.com/x?sig=S3CRET"), Map.of(), "{}", Duration.ofSeconds(5)));

        assertThatThrownBy(() -> sent.get(10, TimeUnit.SECONDS))
                .hasCauseInstanceOf(IllegalArgumentException.class)
                .hasMessageNotContaining("S3CRET");
    }

    @Test
    void aHeaderOkHttpRefusesFailsWithoutBeingQuoted() {
        CompletableFuture<HttpExchange.Response> sent = OkHttpTransport.of(CLIENT)
                .send(new HttpExchange.Request(
                        "POST",
                        URI.create("https://example.com/x"),
                        Map.of("X-Secret", "S3CRET\n"),
                        "{}",
                        Duration.ofSeconds(5)));

        assertThatThrownBy(() -> sent.get(10, TimeUnit.SECONDS))
                .hasCauseInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("X-Secret")
                .hasMessageNotContaining("S3CRET")
                .cause()
                .hasNoCause();
    }

    @Test
    void theLimitIsBounded() {
        assertThatThrownBy(() -> OkHttpTransport.of(CLIENT, 0)).isInstanceOf(IllegalArgumentException.class);
        HttpTransport transport = OkHttpTransport.of(CLIENT, 1);
        assertThat(transport).isNotNull();
    }

    private static URI uri(ServerSocket server, String path) {
        return URI.create("http://127.0.0.1:" + server.getLocalPort() + path);
    }

    /** Answers one request with the given bytes; returns the request head's lines, then its body. */
    private static List<String> serve(ServerSocket server, String answer) {
        try (Socket socket = server.accept()) {
            BufferedReader in =
                    new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8));
            List<String> lines = new ArrayList<>();
            int length = 0;
            String line;
            while ((line = in.readLine()) != null && !line.isEmpty()) {
                lines.add(line);
                if (line.regionMatches(true, 0, "Content-Length:", 0, 15)) {
                    length = Integer.parseInt(line.substring(15).trim());
                }
            }
            // Bytes, not chars: the reader may run past a multi-byte body, which is the end of the stream anyway.
            StringBuilder body = new StringBuilder();
            while (body.toString().getBytes(StandardCharsets.UTF_8).length < length) {
                int c = in.read();
                if (c < 0) {
                    break;
                }
                body.append((char) c);
            }
            lines.add(body.toString());
            OutputStream out = socket.getOutputStream();
            out.write(answer.getBytes(StandardCharsets.US_ASCII));
            out.flush();
            return lines;
        } catch (IOException e) {
            throw new IllegalStateException(e);
        }
    }

    private static void stall(ServerSocket server, CompletableFuture<Void> headSent) {
        try (Socket socket = server.accept()) {
            BufferedReader in =
                    new BufferedReader(new InputStreamReader(socket.getInputStream(), StandardCharsets.US_ASCII));
            String line;
            while ((line = in.readLine()) != null && !line.isEmpty()) {
                // the request head is not looked at
            }
            OutputStream out = socket.getOutputStream();
            out.write("HTTP/1.1 200 OK\r\nContent-Length: 1000\r\n\r\nx".getBytes(StandardCharsets.US_ASCII));
            out.flush();
            headSent.complete(null);
            while (in.read() >= 0) {
                // until the client closes
            }
        } catch (IOException ignored) {
            // a reset is a hang-up too
        }
    }
}
