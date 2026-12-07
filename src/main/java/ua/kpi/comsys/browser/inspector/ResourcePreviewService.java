package ua.kpi.comsys.browser.inspector;

import java.nio.charset.StandardCharsets;
import java.util.concurrent.CompletableFuture;

final class ResourcePreviewService {
    private final ResponseBodyProxy bodies;
    private final ResourcePreviewDecoder textDecoder = new TextPreviewDecoder();
    private final ResourcePreviewDecoder rasterDecoder = new RasterPreviewDecoder();

    ResourcePreviewService(ResponseBodySource source) {
        bodies = new ResponseBodyProxy(source);
    }

    CompletableFuture<ResourcePreview> preview(NetworkResource resource) {
        boolean isImage = resource.isImage();
        boolean showSvgAsText = isImage && resource.mimeType.contains("svg");
        ResourcePreviewDecoder decoder = isImage && !showSvgAsText ? rasterDecoder : textDecoder;
        String charset = showSvgAsText ? StandardCharsets.UTF_8.name() : resource.charset;
        return bodies.fetch(resource).thenApplyAsync(body -> decoder.decode(body, charset));
    }

    void clear() {
        bodies.clear();
    }
}
