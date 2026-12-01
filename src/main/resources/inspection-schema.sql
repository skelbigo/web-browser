CREATE TABLE IF NOT EXISTS inspection_sessions (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    page_url TEXT NOT NULL,
    saved_at TIMESTAMP WITH TIME ZONE NOT NULL
);

CREATE TABLE IF NOT EXISTS resource_requests (
    id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    inspection_id BIGINT NOT NULL REFERENCES inspection_sessions(id) ON DELETE CASCADE,
    url TEXT NOT NULL,
    type TEXT NOT NULL,
    mime_type TEXT NOT NULL,
    status_code INTEGER,
    finished BOOLEAN NOT NULL,
    error TEXT NOT NULL
);

CREATE INDEX IF NOT EXISTS resource_requests_by_inspection ON resource_requests (inspection_id);
