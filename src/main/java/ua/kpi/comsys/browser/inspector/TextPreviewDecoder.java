package ua.kpi.comsys.browser.inspector;

import java.nio.charset.Charset;
import java.nio.charset.StandardCharsets;

final class TextPreviewDecoder extends ResourcePreviewDecoder {
    @Override
    protected ResourcePreview decodeBytes(byte[] bytes, String charset) {
        return new ResourcePreview(new String(bytes, Charset.forName(charset, StandardCharsets.UTF_8)), null);
    }
}
