package ua.kpi.comsys.browser.inspector;

import java.util.concurrent.CompletableFuture;

final class ResourcePreviewService {
    private final ResponseBodyProxy bodies;
    private final ResourcePreviewDecoder textDecoder = new TextPreviewDecoder();
    private final ResourcePreviewDecoder rasterDecoder = new RasterPreviewDecoder();

    ResourcePreviewService(ResponseBodySource source) {
        bodies = new ResponseBodyProxy(source);
    }

    CompletableFuture<ResourcePreview> preview(NetworkResource resource) {
        boolean raster = resource.isImage() && !resource.mimeType.contains("svg");
        ResourcePreviewDecoder decoder = raster ? rasterDecoder : textDecoder;
        String charset = resource.charset;
        return bodies.fetch(resource).thenApplyAsync(body -> decoder.decode(body, charset));
    }

    void clear() {
        bodies.clear();
    }
}
