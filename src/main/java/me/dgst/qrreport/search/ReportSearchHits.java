package me.dgst.qrreport.search;

import java.util.List;

public record ReportSearchHits(List<IndexedReport> reports, long total) {
}
