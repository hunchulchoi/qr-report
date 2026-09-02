package me.dgst.qrreport.search;

import java.util.List;
import java.util.UUID;

import me.dgst.qrreport.auth.AppUserPrincipal;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
class SearchSuggestController {

    private final ReportSearchService reportSearchService;

    SearchSuggestController(ReportSearchService reportSearchService) {
        this.reportSearchService = reportSearchService;
    }

    @GetMapping(value = "/admin/search/suggest", produces = MediaType.APPLICATION_JSON_VALUE)
    SuggestionResponse admin(@RequestParam(required = false) String q) {
        return new SuggestionResponse(reportSearchService.suggest(q, null, false));
    }

    @GetMapping(value = "/client/search/suggest", produces = MediaType.APPLICATION_JSON_VALUE)
    SuggestionResponse client(
            @RequestParam(required = false) String q,
            @AuthenticationPrincipal AppUserPrincipal principal) {
        UUID organizationId = principal == null ? null : principal.organizationId();
        return new SuggestionResponse(reportSearchService.suggest(q, organizationId, true));
    }
}

record SuggestionResponse(List<SearchSuggestion> suggestions) {
}
