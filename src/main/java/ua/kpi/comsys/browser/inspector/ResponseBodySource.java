package ua.kpi.comsys.browser.inspector;

import java.util.concurrent.CompletableFuture;

interface ResponseBodySource {
    CompletableFuture<ResourceBody> fetch(NetworkResource resource);
}
