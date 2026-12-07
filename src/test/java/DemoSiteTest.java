import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.mockStatic;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;
import static org.mockito.Mockito.when;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.concurrent.ExecutorService;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

class DemoSiteTest {
    private HttpServer server;
    private HttpClient client;
    private URI site;

    @BeforeEach
    void startServer() throws IOException {
        server = DemoSite.start(0);
        client = HttpClient.newHttpClient();
        site = URI.create("http://127.0.0.1:" + server.getAddress().getPort());
    }

    @AfterEach
    void stopServer() {
        client.close();
        server.stop(0);
        ((ExecutorService) server.getExecutor()).shutdownNow();
    }

    @Test
    void servesThePageAndEachResourceWithTheCorrectContentType() throws Exception {
        var page = get("/");
        assertEquals(200, page.statusCode());
        assertContentType(page, "text/html; charset=utf-8");
        for (String url : new String[]{"/style.css", "/app.js", "/example.png", "/redirect"}) {
            assertTrue(page.body().contains(url), url);
        }
        assertEquals("no-store", page.headers().firstValue("Cache-Control").orElseThrow());
        assertContentType(get("/style.css"), "text/css; charset=utf-8");
        assertContentType(get("/app.js"), "text/javascript; charset=utf-8");
        assertContentType(get("/example.png"), "image/png");
        assertEquals(204, get("/favicon.ico").statusCode());
    }

    @Test
    void returnsTheRedirectAndTheConfiguredErrors() throws Exception {
        var redirect = get("/redirect");
        assertEquals(302, redirect.statusCode());
        assertEquals("/", redirect.headers().firstValue("Location").orElseThrow());
        assertEquals(404, get("/missing").statusCode());
        assertEquals(502, get("/status/502").statusCode());
        assertEquals(503, get("/status/503").statusCode());
    }

    @Test
    void returnsThePageForTheSlowRoute() throws Exception {
        assertEquals(200, get("/slow").statusCode());
    }

    @Test
    void cancelsTheSlowResponseWhenItsWorkerIsInterrupted() throws Exception {
        var request = mock(HttpExchange.class);
        when(request.getRequestURI()).thenReturn(URI.create("/slow"));
        try {
            Thread.currentThread().interrupt();
            DemoSite.serve(request);
            assertTrue(Thread.currentThread().isInterrupted());
        } finally {
            Thread.interrupted();
        }
        verify(request).getRequestURI();
        verify(request).close();
        verifyNoMoreInteractions(request);
    }

    @Test
    void startsOnTheRequestedPortAndPrintsTheAddress() throws Exception {
        var output = new ByteArrayOutputStream();
        PrintStream previous = System.out;
        try (var printed = new PrintStream(output, true, StandardCharsets.UTF_8);
             var entryPoint = mockStatic(DemoSite.class)) {
            entryPoint.when(() -> DemoSite.main(any(String[].class))).thenCallRealMethod();
            entryPoint.when(() -> DemoSite.start(8765)).thenReturn(server);
            entryPoint.when(() -> DemoSite.start(0)).thenReturn(server);
            System.setOut(printed);
            DemoSite.main(new String[0]);
            DemoSite.main(new String[]{"0"});
            entryPoint.verify(() -> DemoSite.start(8765));
            entryPoint.verify(() -> DemoSite.start(0));
        } finally {
            System.setOut(previous);
        }
        assertEquals(2, output.toString(StandardCharsets.UTF_8).lines()
                .filter(line -> line.equals("Тестова сторінка доступна на " + site + "/"))
                .count());
    }

    private HttpResponse<String> get(String path) throws IOException, InterruptedException {
        var request = HttpRequest.newBuilder(site.resolve(path)).timeout(Duration.ofSeconds(10)).build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    private static void assertContentType(HttpResponse<?> response, String contentType) {
        assertEquals(contentType, response.headers().firstValue("Content-Type").orElseThrow());
    }
}
