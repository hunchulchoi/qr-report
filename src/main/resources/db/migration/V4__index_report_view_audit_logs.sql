CREATE INDEX audit_logs_report_views_idx
    ON audit_logs (target_id, created_at DESC)
    WHERE action = 'REPORT_VIEWED';
