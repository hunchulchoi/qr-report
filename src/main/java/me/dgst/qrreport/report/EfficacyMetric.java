package me.dgst.qrreport.report;

import java.util.ArrayList;
import java.util.List;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;

public record EfficacyMetric(
        String metric,
        String value,
        String period,
        String significance) {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    public static List<EfficacyMetric> parse(String raw) {
        if (raw == null || raw.isBlank()) {
            return List.of();
        }
        try {
            return OBJECT_MAPPER.readValue(raw, new TypeReference<List<EfficacyMetric>>() {});
        } catch (Exception ignored) {
            // 줄바꿈 형태 파싱 지원 (예: 항목명: 수치)
            List<EfficacyMetric> metrics = new ArrayList<>();
            for (String line : raw.split("\\r?\\n")) {
                String trimmed = line.trim();
                if (trimmed.isBlank()) {
                    continue;
                }
                if (trimmed.contains(":") || trimmed.contains("：")) {
                    String[] parts = trimmed.split("[:：]", 2);
                    metrics.add(new EfficacyMetric(parts[0].trim(), parts[1].trim(), "", ""));
                } else {
                    metrics.add(new EfficacyMetric(trimmed, "", "", ""));
                }
            }
            return metrics;
        }
    }
}
