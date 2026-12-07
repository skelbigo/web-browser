import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.Executors;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;

final class DemoSite {
    private static final String LOCAL_HOST = "127.0.0.1";
    private static final int DEFAULT_PORT = 8765;
    private static final int SLOW_RESPONSE_DELAY_MILLIS = 4_000;

    private static final String PAGE = """
            <!doctype html>
            <html lang="uk">
            <head>
              <meta charset="utf-8">
              <title>Тестова сторінка браузера</title>
              <link rel="stylesheet" href="/style.css">
              <script defer src="/app.js"></script>
            </head>
            <body>
              <main id="demo">
                <h1>Тестова сторінка браузера</h1>
                <p id="script-result">Очікування JavaScript</p>
                <img src="/example.png" width="96" height="64" alt="Контрольне зображення">
                <ul><li><a href="/redirect">Перенаправлення 302</a></li></ul>
              </main>
            </body>
            </html>
            """;
    private static final byte[] PNG = Base64.getDecoder().decode(
            "iVBORw0KGgoAAAANSUhEUgAAAGAAAABACAIAAABqVuVZAAAAwUlEQVR4nO3cIRUCARRE0b8cLIoqqzBY"
                    + "DCGoQBD60IA4RCABPLWGc2+AES/ALOu6Dt/tZ+Z4uc9mrqfnduMzc34fthu/PV677db/g0BBoCBQECgI"
                    + "FAQKAgWBgkBBoCBQECgIFAQKAgWBgkBBoCBQECgIFAQKAgWBgkBBoCBQECgIFAQKAgWBgkBBoCBQECgI"
                    + "FAQKAgWBgkBBoCBQECgIFAQKAgWBgkBBoCBQECgIFAQKAgWBgkBBoCBQECgs7nHmpw/yOAa57jNnNQAA"
                    + "AABJRU5ErkJggg==");

    private DemoSite() {
    }

    public static void main(String[] args) throws IOException {
        int port = args.length == 0 ? DEFAULT_PORT : Integer.parseInt(args[0]);
        var server = start(port);
        String address = "http://" + LOCAL_HOST + ":" + server.getAddress().getPort() + "/";
        System.out.println("Тестова сторінка доступна на " + address);
    }

    static HttpServer start(int port) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress(LOCAL_HOST, port), 0);
        server.setExecutor(Executors.newVirtualThreadPerTaskExecutor());
        server.createContext("/", DemoSite::serve);
        server.start();
        return server;
    }

    static void serve(HttpExchange exchange) throws IOException {
        try (exchange) {
            switch (exchange.getRequestURI().getPath()) {
                case "/" -> sendText(exchange, 200, "text/html", PAGE);
                case "/style.css" -> sendText(exchange, 200, "text/css",
                        "#demo { color: #204080; font-family: system-ui; padding: 24px; }");
                case "/app.js" -> sendText(exchange, 200, "text/javascript",
                        "document.querySelector('#script-result').textContent = 'JavaScript виконався';");
                case "/example.png" -> send(exchange, 200, "image/png", PNG);
                case "/redirect" -> {
                    exchange.getResponseHeaders().set("Location", "/");
                    exchange.sendResponseHeaders(302, -1);
                }
                case "/favicon.ico" -> exchange.sendResponseHeaders(204, -1);
                case "/status/502" -> sendText(exchange, 502, "text/plain", "Bad Gateway");
                case "/status/503" -> sendText(exchange, 503, "text/plain", "Service Unavailable");
                case "/slow" -> sendSlowPage(exchange);
                default -> sendText(exchange, 404, "text/plain", "Not Found");
            }
        }
    }

    private static void sendSlowPage(HttpExchange exchange) throws IOException {
        try {
            Thread.sleep(SLOW_RESPONSE_DELAY_MILLIS);
            sendText(exchange, 200, "text/html", PAGE);
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
        }
    }

    private static void sendText(HttpExchange exchange, int code, String type, String body) throws IOException {
        send(exchange, code, type + "; charset=utf-8", body.getBytes(StandardCharsets.UTF_8));
    }

    private static void send(HttpExchange exchange, int code, String type, byte[] body) throws IOException {
        exchange.getResponseHeaders().set("Content-Type", type);
        exchange.getResponseHeaders().set("Cache-Control", "no-store");
        exchange.sendResponseHeaders(code, body.length);
        exchange.getResponseBody().write(body);
    }
}
