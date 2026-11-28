package ua.kpi.comsys.browser.inspector;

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
}
