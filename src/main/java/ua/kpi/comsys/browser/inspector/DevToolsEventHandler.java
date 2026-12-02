package ua.kpi.comsys.browser.inspector;

interface DevToolsEventHandler {
    boolean accepts(String method);

    void handle(String method, String arguments);
}
