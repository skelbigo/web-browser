package ua.kpi.comsys.browser.inspector;

import java.util.Base64;

abstract class ResourcePreviewDecoder {
    final ResourcePreview decode(ResourceBody body, String charset) {
        if (!body.base64Encoded()) {
            return decodePlainText(body.content());
        }
        byte[] bytes = Base64.getDecoder().decode(body.content());
        return decodeBytes(bytes, charset);
    }

    protected ResourcePreview decodePlainText(String content) {
        return new ResourcePreview(content, null);
    }

    protected abstract ResourcePreview decodeBytes(byte[] bytes, String charset);
}
