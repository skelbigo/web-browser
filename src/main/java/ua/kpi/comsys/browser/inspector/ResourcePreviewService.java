package ua.kpi.comsys.browser.inspector;

import java.awt.Image;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

import com.google.gson.JsonObject;
import ua.kpi.comsys.browser.engine.DevTools;

final class ResourcePreviewService {
    private static final int MAX_PREVIEW_WIDTH = 460;
    private static final int MAX_PREVIEW_HEIGHT = 300;
    private final DevTools tools;

    ResourcePreviewService(DevTools tools) {
        this.tools = tools;
    }

    CompletableFuture<ResourcePreview> preview(NetworkResource resource) {
        JsonObject parameters = new JsonObject();
        parameters.addProperty("requestId", resource.id);
        boolean raster = resource.isImage() && !resource.mimeType.contains("svg");
        String charset = resource.charset;
        return tools.call("Network.getResponseBody", parameters)
                .thenApplyAsync(result -> decode(result, raster, charset));
    }

    private static ResourcePreview decode(JsonObject result, boolean raster, String charset) {
        String content = DevTools.text(result, "body");
        if (!result.get("base64Encoded").getAsBoolean()) {
            return new ResourcePreview(raster ? "Не вдалося прочитати зображення." : content, null);
        }

        byte[] bytes = Base64.getDecoder().decode(content);
        if (raster) {
            return decodeImage(bytes);
        }
        return new ResourcePreview(new String(bytes, Charset.forName(charset, StandardCharsets.UTF_8)), null);
    }

    private static ResourcePreview decodeImage(byte[] bytes) {
        try {
            var image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image == null) {
                return new ResourcePreview("Попередній перегляд цього формату недоступний.", null);
            }
            double scale = Math.min(1, Math.min(
                    (double) MAX_PREVIEW_WIDTH / image.getWidth(),
                    (double) MAX_PREVIEW_HEIGHT / image.getHeight()));
            int width = Math.max(1, (int) (image.getWidth() * scale));
            int height = Math.max(1, (int) (image.getHeight() * scale));
            var preview = image.getScaledInstance(width, height, Image.SCALE_SMOOTH);
            return new ResourcePreview("", new ImageIcon(preview));
        } catch (IOException error) {
            return new ResourcePreview("Не вдалося прочитати зображення.", null);
        }
    }
}
