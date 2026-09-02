package me.dgst.qrreport.search;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
class SuggestionCacheRepository {

    private static final TypeReference<List<SearchSuggestion>> SUGGESTIONS = new TypeReference<>() {
    };

    private final JdbcTemplate jdbcTemplate;
    private final ObjectMapper objectMapper;

    SuggestionCacheRepository(JdbcTemplate jdbcTemplate, ObjectMapper objectMapper) {
        this.jdbcTemplate = jdbcTemplate;
        this.objectMapper = objectMapper;
    }

    Optional<List<SearchSuggestion>> find(String query, UUID organizationId, boolean activeOnly) {
        List<String> rows = jdbcTemplate.query(
                """
                        SELECT suggestions::text
                        FROM search_suggestion_cache
                        WHERE cache_key = ?
                        """,
                (rs, rowNum) -> rs.getString(1),
                cacheKey(query, organizationId, activeOnly));
        if (rows.isEmpty()) {
            return Optional.empty();
        }
        try {
            return Optional.of(objectMapper.readValue(rows.get(0), SUGGESTIONS));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to read suggestion cache", exception);
        }
    }

    void put(String query, UUID organizationId, boolean activeOnly, List<SearchSuggestion> suggestions) {
        try {
            jdbcTemplate.update(
                    """
                            INSERT INTO search_suggestion_cache (cache_key, query_text, organization_id, active_only, suggestions)
                            VALUES (?, ?, ?, ?, CAST(? AS jsonb))
                            ON CONFLICT (cache_key) DO UPDATE
                            SET query_text = EXCLUDED.query_text,
                                suggestions = EXCLUDED.suggestions,
                                created_at = CURRENT_TIMESTAMP
                            """,
                    cacheKey(query, organizationId, activeOnly),
                    query,
                    organizationId,
                    activeOnly,
                    objectMapper.writeValueAsString(suggestions));
        } catch (JsonProcessingException exception) {
            throw new IllegalStateException("Failed to write suggestion cache", exception);
        }
    }

    void clear() {
        jdbcTemplate.update("DELETE FROM search_suggestion_cache");
    }

    static String cacheKey(String query, UUID organizationId, boolean activeOnly) {
        String scope = organizationId == null ? "admin" : "org:" + organizationId;
        String payload = scope + '\n' + activeOnly + '\n' + query;
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }
}
