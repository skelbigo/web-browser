package ua.kpi.comsys.browser.inspector;

import java.awt.Image;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import javax.imageio.ImageIO;
import javax.swing.ImageIcon;

final class RasterPreviewDecoder extends ResourcePreviewDecoder {
    private static final double MAX_PREVIEW_WIDTH = 460;
    private static final double MAX_PREVIEW_HEIGHT = 300;

    @Override
    protected ResourcePreview decodePlainText(String content) {
        return new ResourcePreview("Не вдалося прочитати зображення.", null);
    }

    @Override
    protected ResourcePreview decodeBytes(byte[] bytes, String charset) {
        try {
            var image = ImageIO.read(new ByteArrayInputStream(bytes));
            if (image != null) {
                double widthScale = MAX_PREVIEW_WIDTH / image.getWidth();
                double heightScale = MAX_PREVIEW_HEIGHT / image.getHeight();
                double scale = Math.min(1, Math.min(widthScale, heightScale));
                int width = Math.max(1, (int) (image.getWidth() * scale));
                int height = Math.max(1, (int) (image.getHeight() * scale));
                var resized = image.getScaledInstance(width, height, Image.SCALE_SMOOTH);
                return new ResourcePreview("", new ImageIcon(resized));
            }
        } catch (IOException error) {
            return new ResourcePreview("Не вдалося прочитати зображення.", null);
        }
        return new ResourcePreview("Попередній перегляд цього формату недоступний.", null);
    }
}
