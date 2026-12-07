package ua.kpi.comsys.browser.inspector;

import java.time.Instant;
import java.util.Set;
import java.util.function.Consumer;

import com.google.gson.JsonObject;
import ua.kpi.comsys.browser.engine.DevTools;
import ua.kpi.comsys.browser.storage.InspectionSnapshot;

final class NetworkMonitor implements DevToolsEventHandler {
    private static final String FRAME_NAVIGATED = "Page.frameNavigated";
    private static final String REQUEST_SENT = "Network.requestWillBeSent";
    private static final String RESPONSE_RECEIVED = "Network.responseReceived";
    private static final String LOAD_FINISHED = "Network.loadingFinished";
    private static final String LOAD_FAILED = "Network.loadingFailed";
    private static final Set<String> HANDLED_METHODS = Set.of(
            FRAME_NAVIGATED, REQUEST_SENT, RESPONSE_RECEIVED, LOAD_FINISHED, LOAD_FAILED);

    private final ResourceTableModel resources;
    private final Runnable documentChanged;
    private final Consumer<NetworkResource> resourceChanged;
    private String mainFrameId = "";
    private String documentRequestId = "";
    private String documentLoaderId = "";
    private String activeLoaderId = "";

    NetworkMonitor(ResourceTableModel resources, Runnable documentChanged, Consumer<NetworkResource> resourceChanged) {
        this.resources = resources;
        this.documentChanged = documentChanged;
        this.resourceChanged = resourceChanged;
    }

    @Override
    public boolean accepts(String method) {
        return HANDLED_METHODS.contains(method);
    }

    @Override
    public void handle(String method, String eventJson) {
        JsonObject event = DevTools.object(eventJson);
        NetworkResource updated = switch (method) {
            case FRAME_NAVIGATED -> {
                updateMainFrame(event.getAsJsonObject("frame"));
                yield null;
            }
            case REQUEST_SENT -> {
                requestStarted(event);
                yield null;
            }
            case RESPONSE_RECEIVED -> resources.response(DevTools.text(event, "requestId"),
                    DevTools.text(event, "type"), event.getAsJsonObject("response"));
            case LOAD_FINISHED -> resources.finish(DevTools.text(event, "requestId"), "");
            case LOAD_FAILED -> resources.finish(DevTools.text(event, "requestId"), DevTools.text(event, "errorText"));
            default -> throw new IllegalArgumentException("Unsupported DevTools event: " + method);
        };
        resourceChanged.accept(updated);
    }

    void setMainFrame(String frameId) {
        mainFrameId = frameId;
    }

    boolean canSaveInspection() {
        return completedDocument() != null;
    }

    InspectionSnapshot snapshot() {
        NetworkResource document = completedDocument();
        return document == null ? null : new InspectionSnapshot(document.url, Instant.now(), resources.snapshot());
    }

    private NetworkResource completedDocument() {
        if (activeLoaderId.isEmpty() || !activeLoaderId.equals(documentLoaderId)) {
            return null;
        }
        NetworkResource document = resources.find(documentRequestId);
        return document != null && document.finished && document.canOpen() ? document : null;
    }

    private void updateMainFrame(JsonObject frame) {
        if (!frame.has("parentId")) {
            mainFrameId = DevTools.text(frame, "id");
            activeLoaderId = DevTools.text(frame, "loaderId");
        }
    }

    private void requestStarted(JsonObject event) {
        String requestId = DevTools.text(event, "requestId");
        String resourceType = DevTools.text(event, "type");
        String frameId = DevTools.text(event, "frameId");
        boolean isMainDocument = "Document".equals(resourceType) && mainFrameId.equals(frameId);
        if (isMainDocument && !documentRequestId.equals(requestId)) {
            documentRequestId = requestId;
            documentLoaderId = DevTools.text(event, "loaderId");
            resources.clear();
            documentChanged.run();
        }
        String url = DevTools.text(event.getAsJsonObject("request"), "url");
        resources.request(requestId, url, resourceType);
    }
}
