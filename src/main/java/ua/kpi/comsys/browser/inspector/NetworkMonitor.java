package ua.kpi.comsys.browser.inspector;

import java.time.Instant;
import java.util.Set;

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
    private final Runnable stateChanged;
    private String mainFrame = "";
    private String documentRequestId = "";
    private String documentLoader = "";
    private String activeLoader = "";

    NetworkMonitor(ResourceTableModel resources, Runnable documentChanged, Runnable stateChanged) {
        this.resources = resources;
        this.documentChanged = documentChanged;
        this.stateChanged = stateChanged;
    }

    @Override
    public boolean accepts(String method) {
        return HANDLED_METHODS.contains(method);
    }

    @Override
    public void handle(String method, String arguments) {
        JsonObject event = DevTools.object(arguments);
        switch (method) {
            case FRAME_NAVIGATED -> updateMainFrame(event.getAsJsonObject("frame"));
            case REQUEST_SENT -> requestStarted(event);
            case RESPONSE_RECEIVED -> resources.response(DevTools.text(event, "requestId"),
                    DevTools.text(event, "type"), event.getAsJsonObject("response"));
            case LOAD_FINISHED -> resources.finish(DevTools.text(event, "requestId"), "");
            case LOAD_FAILED -> resources.finish(DevTools.text(event, "requestId"), DevTools.text(event, "errorText"));
            default -> throw new IllegalArgumentException("Unsupported DevTools event: " + method);
        }
        stateChanged.run();
    }

    void setMainFrame(String frameId) {
        mainFrame = frameId;
    }

    boolean canSaveInspection() {
        return completedDocument() != null;
    }

    InspectionSnapshot snapshot() {
        NetworkResource document = completedDocument();
        return document == null ? null : new InspectionSnapshot(document.url, Instant.now(), resources.snapshot());
    }

    private NetworkResource completedDocument() {
        if (activeLoader.isEmpty() || !activeLoader.equals(documentLoader)) {
            return null;
        }
        NetworkResource document = resources.find(documentRequestId);
        return document != null && document.finished && document.canOpen() ? document : null;
    }

    private void updateMainFrame(JsonObject frame) {
        if (!frame.has("parentId")) {
            setMainFrame(DevTools.text(frame, "id"));
            activeLoader = DevTools.text(frame, "loaderId");
        }
    }

    private void requestStarted(JsonObject event) {
        String requestId = DevTools.text(event, "requestId");
        String resourceType = DevTools.text(event, "type");
        String frameId = DevTools.text(event, "frameId");
        boolean isMainDocument = "Document".equals(resourceType) && mainFrame.equals(frameId);
        if (isMainDocument && !documentRequestId.equals(requestId)) {
            documentRequestId = requestId;
            documentLoader = DevTools.text(event, "loaderId");
            resources.clear();
            documentChanged.run();
        }
        if (event.has("redirectResponse")) {
            resources.redirect(requestId, resourceType, event.getAsJsonObject("redirectResponse"));
        }
        String url = DevTools.text(event.getAsJsonObject("request"), "url");
        resources.request(requestId, url, resourceType);
    }
}
