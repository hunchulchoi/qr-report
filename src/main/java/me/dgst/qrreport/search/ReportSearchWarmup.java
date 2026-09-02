package me.dgst.qrreport.search;

import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
class ReportSearchWarmup {

    private final ReportSearchService reportSearchService;

    ReportSearchWarmup(ReportSearchService reportSearchService) {
        this.reportSearchService = reportSearchService;
    }

    @EventListener(ApplicationReadyEvent.class)
    void rebuildIndex() {
        reportSearchService.rebuild();
    }
}
