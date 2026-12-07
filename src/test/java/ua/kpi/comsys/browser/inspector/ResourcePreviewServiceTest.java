package ua.kpi.comsys.browser.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.atomic.AtomicInteger;
import javax.imageio.ImageIO;

import org.junit.jupiter.api.Test;

class ResourcePreviewServiceTest {
    @Test
    void decodesTextAndReusesTheBodyUntilThePageChanges() {
        String text = "Приклад CSS";
        var css = new NetworkResource("css", "https://example.test/style.css", "Stylesheet");
        css.charset = "windows-1251";
        var requests = new AtomicInteger();
        var service = new ResourcePreviewService(resource -> {
            requests.incrementAndGet();
            return CompletableFuture.completedFuture(encoded(text.getBytes(Charset.forName(css.charset))));
        });

        assertEquals(new ResourcePreview(text, null), service.preview(css).join());
        assertEquals(text, service.preview(css).join().text());
        assertEquals(1, requests.get());
        service.clear();
        assertEquals(text, service.preview(css).join().text());
        assertEquals(2, requests.get());
    }

    @Test
    void showsSvgAsUtf8TextAndPreservesPlainText() {
        var svg = new NetworkResource("svg", "https://example.test/logo.svg", "Image");
        svg.mimeType = "image/svg+xml";
        svg.charset = "windows-1251";
        String document = "<svg><title>Логотип</title></svg>";
        var service = previewing(encoded(document.getBytes(StandardCharsets.UTF_8)));
        assertEquals(new ResourcePreview(document, null), service.preview(svg).join());

        var script = new NetworkResource("js", "https://example.test/app.js", "Script");
        assertEquals("run()", previewing(new ResourceBody("run()", false)).preview(script).join().text());
        assertEquals("ok", previewing(encoded("ok".getBytes(StandardCharsets.UTF_8))).preview(script).join().text());
    }

    @Test
    void scalesRasterImagesAndReportsUnsupportedFormats() throws Exception {
        var large = new BufferedImage(1000, 500, BufferedImage.TYPE_INT_RGB);
        var png = new ByteArrayOutputStream();
        ImageIO.write(large, "png", png);
        var image = new NetworkResource("png", "https://example.test/preview.png", "Image");

        var preview = previewing(encoded(png.toByteArray())).preview(image).join();
        assertEquals(460, preview.image().getIconWidth());
        assertEquals(230, preview.image().getIconHeight());
        assertEquals("", preview.text());

        var unsupported = previewing(encoded(new byte[]{1, 2, 3})).preview(image).join();
        assertNull(unsupported.image());
        assertTrue(unsupported.text().contains("Відкрити ресурс"));

        byte[] brokenPng = java.util.Arrays.copyOf(png.toByteArray(), 19);
        var broken = previewing(encoded(brokenPng)).preview(image).join();
        assertEquals("Не вдалося прочитати зображення.", broken.text());
        assertNull(broken.image());
    }

    @Test
    void showsTheRequestStatusAndRecognizesSupportedResourceTypes() {
        var resource = new NetworkResource("id", "HTTPS://example.test/", "Other");
        assertTrue(resource.canOpen());
        assertEquals("—", resource.code());
        assertFalse(resource.isImage());
        assertFalse(resource.isText());

        resource.mimeType = "image/png";
        assertTrue(resource.isImage());
        resource.status = 200;
        assertEquals("/  •  image/png  •  200", resource.description());

        resource.url = "data:example";
        assertFalse(resource.canOpen());
        assertEquals("Other  •  image/png  •  200", resource.description());
        resource.url = "not a URI";
        assertEquals("Other  •  image/png  •  200", resource.description());
        resource.url = "https://example.test";
        assertEquals("Other  •  image/png  •  200", resource.description());

        for (String mimeType : new String[]{"text/plain", "application/javascript", "application/json",
                                            "application/xml"}) {
            resource.mimeType = mimeType;
            assertTrue(resource.isText(), mimeType);
        }
        resource.mimeType = "application/octet-stream";
        resource.type = "Stylesheet";
        assertTrue(resource.isText());
        resource.type = "Script";
        assertTrue(resource.isText());
    }

    private static ResourceBody encoded(byte[] bytes) {
        return new ResourceBody(Base64.getEncoder().encodeToString(bytes), true);
    }

    private static ResourcePreviewService previewing(ResourceBody body) {
        return new ResourcePreviewService(resource -> CompletableFuture.completedFuture(body));
    }
}
