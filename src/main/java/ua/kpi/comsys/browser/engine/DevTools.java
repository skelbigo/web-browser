package ua.kpi.comsys.browser.engine;

import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import org.cef.browser.CefDevToolsClient;

public final class DevTools {
    private final CefDevToolsClient client;

    public DevTools(CefDevToolsClient client) {
        this.client = client;
    }

    public CompletableFuture<JsonObject> call(String method) {
        return call(method, new JsonObject());
    }

    public CompletableFuture<JsonObject> call(String method, JsonObject parameters) {
        return client.executeDevToolsMethod(method, parameters.toString())
                .orTimeout(10, TimeUnit.SECONDS)
                .thenApply(DevTools::object);
    }

    public void addListener(CefDevToolsClient.EventListener listener) {
        client.addEventListener(listener);
    }

    public static JsonObject object(String json) {
        return JsonParser.parseString(json).getAsJsonObject();
    }

    public static String text(JsonObject json, String key) {
        JsonElement value = json.get(key);
        return value != null && value.isJsonPrimitive() ? value.getAsString() : "";
    }
}
