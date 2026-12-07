package ua.kpi.comsys.browser.inspector;

import java.util.Base64;

abstract class ResourcePreviewDecoder {
    final ResourcePreview decode(ResourceBody body, String charset) {
        if (!body.base64Encoded()) {
            return new ResourcePreview(body.content(), null);
        }
        byte[] bytes = Base64.getDecoder().decode(body.content());
        return decodeBytes(bytes, charset);
    }

    protected abstract ResourcePreview decodeBytes(byte[] bytes, String charset);
}
