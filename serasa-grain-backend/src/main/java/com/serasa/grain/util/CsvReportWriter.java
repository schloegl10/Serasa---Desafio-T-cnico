package com.serasa.grain.util;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;

import java.util.List;
import java.util.function.Function;

public final class CsvReportWriter {

    private CsvReportWriter() {
    }

    public static <T> ResponseEntity<String> toCsvResponse(
            List<T> rows,
            String filename,
            String[] headers,
            Function<T, String[]> rowMapper) {
        StringBuilder csv = new StringBuilder();
        csv.append(String.join(",", headers)).append('\n');
        for (T row : rows) {
            csv.append(String.join(",", escape(rowMapper.apply(row)))).append('\n');
        }
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + filename + "\"")
                .contentType(new MediaType("text", "csv"))
                .body(csv.toString());
    }

    private static String[] escape(String[] values) {
        return java.util.Arrays.stream(values)
                .map(CsvReportWriter::escapeField)
                .toArray(String[]::new);
    }

    private static String escapeField(String value) {
        if (value == null) {
            return "";
        }
        if (value.contains(",") || value.contains("\"") || value.contains("\n")) {
            return "\"" + value.replace("\"", "\"\"") + "\"";
        }
        return value;
    }
}
