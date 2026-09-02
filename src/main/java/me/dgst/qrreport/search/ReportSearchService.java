package me.dgst.qrreport.search;

import java.util.List;
import java.util.UUID;

import me.dgst.qrreport.report.ReportRepository;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReportSearchService {

    private final ReportLuceneIndex index;
    private final ReportRepository reportRepository;
    private final SuggestionCacheRepository suggestionCache;

    public ReportSearchService(
            ReportLuceneIndex index,
            ReportRepository reportRepository,
            SuggestionCacheRepository suggestionCache) {
        this.index = index;
        this.reportRepository = reportRepository;
        this.suggestionCache = suggestionCache;
    }

    public ReportSearchHits searchHits(String query, UUID organizationId, boolean activeOnly, Pageable pageable) {
        return index.search(query, organizationId, activeOnly, pageable.getPageNumber(), pageable.getPageSize());
    }

    public List<String> suggest(String query, UUID organizationId, boolean activeOnly) {
        String normalized = query == null ? "" : query.trim();
        if (normalized.isEmpty()) {
            return List.of();
        }
        if (normalized.length() > 200) {
            normalized = normalized.substring(0, 200);
        }
        String cacheQuery = normalized;
        return suggestionCache.find(cacheQuery, organizationId, activeOnly)
                .orElseGet(() -> {
                    List<String> suggestions = index.suggest(cacheQuery, organizationId, activeOnly, 8);
                    suggestionCache.put(cacheQuery, organizationId, activeOnly, suggestions);
                    return suggestions;
                });
    }

    public void index(IndexedReport report) {
        index.upsert(report);
        index.commit();
        suggestionCache.clear();
    }

    @Transactional(readOnly = true)
    public void rebuild() {
        index.deleteAll();
        reportRepository.findAllNotDeletedWithOrganization().forEach(report -> index.upsert(IndexedReport.from(report)));
        index.commit();
        suggestionCache.clear();
    }
}
