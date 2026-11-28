package ua.kpi.comsys.browser.inspector;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonObject;
import ua.kpi.comsys.browser.engine.DevTools;

final class ResourcePreviewService {
    private final DevTools tools;

    ResourcePreviewService(DevTools tools) {
        this.tools = tools;
    }

    CompletableFuture<String> preview(NetworkResource resource) {
        JsonObject parameters = new JsonObject();
        parameters.addProperty("requestId", resource.id);
        String charset = resource.charset;
        return tools.call("Network.getResponseBody", parameters)
                .thenApplyAsync(result -> decodeText(result, charset));
    }

    private static String decodeText(JsonObject result, String charset) {
        String content = DevTools.text(result, "body");
        if (result.get("base64Encoded").getAsBoolean()) {
            byte[] bytes = Base64.getDecoder().decode(content);
            return new String(bytes, Charset.forName(charset, StandardCharsets.UTF_8));
        }
        return content;
    }
}
