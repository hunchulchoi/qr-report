package me.dgst.qrreport.search;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;

class SearchHighlighterTest {

    @Test
    void wrapsKoreanSubstringInMarkAndEscapesHtml() {
        assertThat(SearchHighlighter.highlight("피부자극시험", "피부"))
                .isEqualTo("<mark>피부</mark>자극시험");
        assertThat(SearchHighlighter.highlight("피부자극시험", "자극"))
                .isEqualTo("피부<mark>자극</mark>시험");
        assertThat(SearchHighlighter.highlight("a<b>c", "a"))
                .isEqualTo("<mark>a</mark>&lt;b&gt;c");
    }

    @Test
    void returnsEscapedTextWhenQueryIsBlank() {
        assertThat(SearchHighlighter.highlight("피부 <제품>", "  ")).isEqualTo("피부 &lt;제품&gt;");
    }
}
