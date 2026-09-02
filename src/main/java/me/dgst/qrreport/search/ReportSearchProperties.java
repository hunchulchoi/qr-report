package me.dgst.qrreport.search;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "qr-report.search")
public record ReportSearchProperties(String indexDirectory) {

    public ReportSearchProperties {
        if (indexDirectory == null || indexDirectory.isBlank()) {
            indexDirectory = "./data/lucene";
        }
    }
}
