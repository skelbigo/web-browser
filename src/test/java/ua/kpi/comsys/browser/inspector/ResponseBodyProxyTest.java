package ua.kpi.comsys.browser.inspector;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotSame;
import static org.junit.jupiter.api.Assertions.assertSame;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.ArrayList;
import java.util.concurrent.CompletableFuture;

import org.junit.jupiter.api.Test;

class ResponseBodyProxyTest {
    @Test
    void sharesARequestAndDoesNotReuseTheBodyForARedirectWithTheSameId() {
        var requests = new ArrayList<NetworkResource>();
        var proxy = new ResponseBodyProxy(resource -> {
            requests.add(resource);
            return new CompletableFuture<>();
        });
        var original = new NetworkResource("same-id", "https://example.org/redirect", "Document");
        var redirected = new NetworkResource("same-id", "https://example.org/final", "Document");

        assertTrue(requests.isEmpty());
        var pending = proxy.fetch(original);
        assertSame(pending, proxy.fetch(original));
        pending.complete(new ResourceBody("original", false));
        assertSame(pending, proxy.fetch(original));

        var next = proxy.fetch(redirected);
        assertNotSame(pending, next);
        proxy.clear();
        assertNotSame(next, proxy.fetch(redirected));
        assertEquals(3, requests.size());
    }

    @Test
    void retriesAfterAResponseBodyRequestFails() {
        var first = new CompletableFuture<ResourceBody>();
        var next = new CompletableFuture<ResourceBody>();
        var proxy = new ResponseBodyProxy(resource -> first.isDone() ? next : first);
        var resource = new NetworkResource("id", "https://example.org/app.js", "Script");

        assertSame(first, proxy.fetch(resource));
        first.completeExceptionally(new IllegalStateException("Body not available"));
        assertSame(next, proxy.fetch(resource));
    }
}
