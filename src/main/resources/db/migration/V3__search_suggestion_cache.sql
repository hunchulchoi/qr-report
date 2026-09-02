CREATE UNLOGGED TABLE search_suggestion_cache (
    cache_key VARCHAR(64) PRIMARY KEY,
    query_text VARCHAR(200) NOT NULL,
    organization_id UUID,
    active_only BOOLEAN NOT NULL,
    suggestions JSONB NOT NULL,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);
