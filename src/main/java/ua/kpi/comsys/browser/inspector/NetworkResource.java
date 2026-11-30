package ua.kpi.comsys.browser.inspector;

import java.net.URI;
import java.util.Locale;

final class NetworkResource {
    final String id;
    String url;
    String type;
    String mimeType = "";
    String charset = "";
    String error = "";
    int status;
    boolean finished;
    boolean redirected;

    NetworkResource(String id, String url, String type) {
        this.id = id;
        this.url = url;
        this.type = type;
    }

    String code() {
        if (!error.isEmpty()) {
            return "Збій";
        }
        return status == 0 ? "—" : Integer.toString(status);
    }

    boolean isImage() {
        return "Image".equals(type) || mimeType.startsWith("image/");
    }

    boolean isText() {
        return "Script".equals(type) || "Stylesheet".equals(type) || mimeType.startsWith("text/css")
                || mimeType.contains("javascript") || mimeType.contains("ecmascript");
    }

    boolean canOpen() {
        String lower = url.toLowerCase(Locale.ROOT);
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    String description() {
        String name;
        try {
            name = URI.create(url).getPath();
        } catch (IllegalArgumentException error) {
            name = "";
        }
        if (name == null || name.isEmpty()) {
            name = type;
        }
        return name + "  •  " + mimeType + "  •  " + code();
    }
}
