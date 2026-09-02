package me.dgst.qrreport.search;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonProperty;

@JsonIgnoreProperties(ignoreUnknown = true)
public record SearchSuggestion(
        SearchMatchKind kind,
        String text,
        String highlightedHtml) {

    @JsonProperty("kindLabel")
    public String kindLabel() {
        return kind.label();
    }
}
