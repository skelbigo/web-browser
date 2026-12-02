package ua.kpi.comsys.browser.inspector;

import java.util.concurrent.CompletableFuture;

import com.google.gson.JsonObject;
import ua.kpi.comsys.browser.engine.DevTools;

final class DevToolsResponseBodySource implements ResponseBodySource {
    private final DevTools tools;

    DevToolsResponseBodySource(DevTools tools) {
        this.tools = tools;
    }

    @Override
    public CompletableFuture<ResourceBody> fetch(NetworkResource resource) {
        JsonObject parameters = new JsonObject();
        parameters.addProperty("requestId", resource.id);
        return tools.call("Network.getResponseBody", parameters)
                .thenApply(result -> new ResourceBody(DevTools.text(result, "body"),
                        result.get("base64Encoded").getAsBoolean()));
    }
}
