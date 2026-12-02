package ua.kpi.comsys.browser.inspector;

import java.util.concurrent.CompletableFuture;

final class ResponseBodyProxy implements ResponseBodySource {
    private final ResponseBodySource source;
    private NetworkResource cachedResource;
    private CompletableFuture<ResourceBody> cachedBody;

    ResponseBodyProxy(ResponseBodySource source) {
        this.source = source;
    }

    @Override
    public synchronized CompletableFuture<ResourceBody> fetch(NetworkResource resource) {
        if (cachedBody == null || resource != cachedResource || cachedBody.isCompletedExceptionally()) {
            cachedBody = source.fetch(resource);
            cachedResource = resource;
        }
        return cachedBody;
    }

    synchronized void clear() {
        cachedResource = null;
        cachedBody = null;
    }
}
