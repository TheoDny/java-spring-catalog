-- Append-only application logs for Manager+: business AUDIT rows and HTTP/job ERROR rows.
CREATE TABLE application_logs (
    id uuid PRIMARY KEY,
    created_at timestamptz NOT NULL DEFAULT now(),
    kind text NOT NULL CHECK (kind IN ('AUDIT', 'ERROR')),
    actor_kind text NOT NULL CHECK (actor_kind IN ('ACCOUNT', 'GUEST', 'SYSTEM')),
    actor_account_id uuid REFERENCES accounts (id) ON DELETE RESTRICT,
    action text NOT NULL CHECK (char_length(action) BETWEEN 1 AND 80),
    resource_type text CHECK (resource_type IS NULL OR char_length(resource_type) BETWEEN 1 AND 40),
    resource_id uuid,
    summary text NOT NULL CHECK (char_length(summary) BETWEEN 1 AND 500),
    http_method text CHECK (http_method IS NULL OR char_length(http_method) BETWEEN 1 AND 16),
    http_path text CHECK (http_path IS NULL OR char_length(http_path) BETWEEN 1 AND 500),
    http_status integer CHECK (http_status IS NULL OR (http_status BETWEEN 100 AND 599)),
    error_code text CHECK (error_code IS NULL OR char_length(error_code) BETWEEN 1 AND 64),
    stack_trace text CHECK (stack_trace IS NULL OR char_length(stack_trace) BETWEEN 1 AND 8000),
    CONSTRAINT application_logs_actor_account CHECK (
        (actor_kind = 'ACCOUNT' AND actor_account_id IS NOT NULL)
        OR (actor_kind IN ('GUEST', 'SYSTEM') AND actor_account_id IS NULL)
    ),
    CONSTRAINT application_logs_error_fields CHECK (
        (kind = 'AUDIT' AND stack_trace IS NULL AND http_status IS NULL)
        OR (kind = 'ERROR')
    )
);

CREATE INDEX application_logs_created ON application_logs (created_at DESC);
CREATE INDEX application_logs_kind_created ON application_logs (kind, created_at DESC);
