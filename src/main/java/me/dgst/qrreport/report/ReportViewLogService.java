package me.dgst.qrreport.report;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@Transactional(readOnly = true)
public class ReportViewLogService {

    private final NamedParameterJdbcTemplate jdbcTemplate;

    public ReportViewLogService(NamedParameterJdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    public Map<UUID, Long> countsFor(Collection<UUID> reportIds) {
        if (reportIds.isEmpty()) {
            return Map.of();
        }
        return jdbcTemplate.query("""
                        SELECT target_id, count(*) AS view_count
                        FROM audit_logs
                        WHERE action = 'REPORT_VIEWED' AND target_id IN (:reportIds)
                        GROUP BY target_id
                        """,
                new MapSqlParameterSource("reportIds", reportIds),
                resultSet -> {
                    var counts = new java.util.HashMap<UUID, Long>();
                    while (resultSet.next()) {
                        counts.put(resultSet.getObject("target_id", UUID.class), resultSet.getLong("view_count"));
                    }
                    return Map.copyOf(counts);
                });
    }

    public List<ReportViewLogRow> history(UUID reportId) {
        return jdbcTemplate.query("""
                        SELECT audit.created_at, audit.ip_address, viewer.email,
                               viewer.display_name, organization.name AS organization_name,
                               qr.public_token
                        FROM audit_logs audit
                        LEFT JOIN users viewer ON viewer.id = audit.actor_id
                        LEFT JOIN organizations organization ON organization.id = viewer.organization_id
                        LEFT JOIN qr_codes qr ON qr.report_id = audit.target_id
                        WHERE audit.action = 'REPORT_VIEWED' AND audit.target_id = :reportId
                        ORDER BY audit.created_at DESC
                        LIMIT 100
                        """,
                new MapSqlParameterSource("reportId", reportId),
                (resultSet, rowNum) -> new ReportViewLogRow(
                        resultSet.getObject("created_at", java.time.OffsetDateTime.class).toInstant(),
                        resultSet.getString("email"),
                        resultSet.getString("display_name"),
                        resultSet.getString("organization_name"),
                        resultSet.getString("ip_address"),
                        resultSet.getString("public_token")));
    }

    public long count(UUID reportId) {
        Long count = jdbcTemplate.queryForObject("""
                        SELECT count(*) FROM audit_logs
                        WHERE action = 'REPORT_VIEWED' AND target_id = :reportId
                        """,
                new MapSqlParameterSource("reportId", reportId),
                Long.class);
        return count == null ? 0 : count;
    }
}

record ReportViewLogRow(
        Instant viewedAt,
        String viewerEmail,
        String viewerDisplayName,
        String organizationName,
        String ipAddress,
        String publicToken) {
}
