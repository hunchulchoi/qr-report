package me.dgst.qrreport.search;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Instant;
import java.util.UUID;

import org.junit.jupiter.api.Test;

class ReportLuceneIndexTest {

    @Test
    void noriSearchMatchesDecompoundedKoreanTokens() throws Exception {
        UUID organizationId = UUID.randomUUID();
        try (ReportLuceneIndex index = ReportLuceneIndex.inMemory()) {
            index.upsert(document(organizationId, "R-KO-1", "피부자극시험", "보습력 평가"));
            index.commit();

            assertThat(index.search("피부", null).stream().map(IndexedReport::reportNumber))
                    .containsExactly("R-KO-1");
            assertThat(index.search("자극", null).stream().map(IndexedReport::reportNumber))
                    .containsExactly("R-KO-1");
            assertThat(index.search("보습", null).stream().map(IndexedReport::reportNumber))
                    .containsExactly("R-KO-1");
        }
    }

    @Test
    void searchAndSuggestMatchSkippedWordsInProductName() {
        UUID organizationId = UUID.randomUUID();
        try (ReportLuceneIndex index = ReportLuceneIndex.inMemory()) {
            index.upsert(document(organizationId, "R-RAON-1", "라온 히알루론 수분크림", "보습력 평가"));
            index.commit();

            assertThat(index.search("라온 수분", null).stream().map(IndexedReport::productName))
                    .containsExactly("라온 히알루론 수분크림");
            assertThat(index.suggest("라온 수분", null))
                    .extracting(SearchSuggestion::text)
                    .contains("라온 히알루론 수분크림", "R-RAON-1");
            assertThat(index.suggest("라온 수분", null))
                    .filteredOn(suggestion -> suggestion.kind() == SearchMatchKind.REPORT)
                    .first()
                    .satisfies(suggestion -> {
                        assertThat(suggestion.text()).isEqualTo("R-RAON-1");
                        assertThat(suggestion.highlightedHtml())
                                .contains("R-RAON-1")
                                .contains("라온")
                                .contains("보습력 평가");
                    });
        }
    }

    @Test
    void suggestCompletesKoreanPrefixFromProductName() throws Exception {
        UUID organizationId = UUID.randomUUID();
        try (ReportLuceneIndex index = ReportLuceneIndex.inMemory()) {
            index.upsert(document(organizationId, "R-KO-1", "피부자극시험", "보습력 평가"));
            index.commit();

            assertThat(index.suggest("피", null))
                    .extracting(SearchSuggestion::text)
                    .contains("피부자극시험");
            assertThat(index.suggest("피", null))
                    .extracting(SearchSuggestion::kind)
                    .contains(SearchMatchKind.PRODUCT);
            assertThat(index.suggest("피", null).getFirst().highlightedHtml()).contains("<mark>");
            assertThat(index.suggest("보습", null))
                    .extracting(SearchSuggestion::text)
                    .contains("보습력 평가");
        }
    }

    @Test
    void searchAndSuggestStayInsideOrganization() {
        UUID orgA = UUID.randomUUID();
        UUID orgB = UUID.randomUUID();
        try (ReportLuceneIndex index = ReportLuceneIndex.inMemory()) {
            index.upsert(document(orgA, "A-1", "피부자극시험", "보습력 평가"));
            index.upsert(document(orgB, "B-1", "피부장벽시험", "탄력 평가"));
            index.commit();

            assertThat(index.search("피부", orgA).stream().map(IndexedReport::reportNumber))
                    .containsExactly("A-1");
            assertThat(index.suggest("피", orgB))
                    .extracting(SearchSuggestion::text)
                    .contains("피부장벽시험")
                    .doesNotContain("피부자극시험");
        }
    }

    private static IndexedReport document(UUID organizationId, String reportNumber, String productName, String testName) {
        return new IndexedReport(
                UUID.randomUUID(),
                organizationId,
                "고객사",
                reportNumber,
                productName,
                testName,
                "홍반 없음",
                "ACTIVE",
                false,
                Instant.parse("2026-09-02T00:00:00Z"));
    }
}
