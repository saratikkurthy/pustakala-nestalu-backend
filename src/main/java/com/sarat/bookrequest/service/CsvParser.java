package com.sarat.bookrequest.service;

import java.util.ArrayList;
import java.util.List;

/**
 * Minimal RFC-4180-style CSV parser: handles quoted fields, commas inside
 * quotes, escaped double-quotes ("") and CRLF/LF line endings.
 * Returns rows of field values; the first row is the header.
 */
final class CsvParser {

    private CsvParser() {
    }

    static List<List<String>> parse(String csv) {
        List<List<String>> rows = new ArrayList<>();
        if (csv == null || csv.isBlank()) {
            return rows;
        }
        // Strip a UTF-8 BOM if present (Excel often adds one).
        if (csv.charAt(0) == '﻿') {
            csv = csv.substring(1);
        }
        List<String> row = new ArrayList<>();
        StringBuilder field = new StringBuilder();
        boolean inQuotes = false;
        int i = 0;
        int n = csv.length();
        while (i < n) {
            char c = csv.charAt(i);
            if (inQuotes) {
                if (c == '"') {
                    if (i + 1 < n && csv.charAt(i + 1) == '"') {
                        field.append('"');
                        i += 2;
                    } else {
                        inQuotes = false;
                        i++;
                    }
                } else {
                    field.append(c);
                    i++;
                }
            } else if (c == '"') {
                inQuotes = true;
                i++;
            } else if (c == ',') {
                row.add(field.toString());
                field.setLength(0);
                i++;
            } else if (c == '\r' || c == '\n') {
                // End of row (treat CRLF as one break).
                if (c == '\r' && i + 1 < n && csv.charAt(i + 1) == '\n') {
                    i++;
                }
                row.add(field.toString());
                field.setLength(0);
                rows.add(row);
                row = new ArrayList<>();
                i++;
            } else {
                field.append(c);
                i++;
            }
        }
        // Last field/row without a trailing newline.
        if (field.length() > 0 || !row.isEmpty()) {
            row.add(field.toString());
            rows.add(row);
        }
        // Drop fully-empty trailing rows.
        rows.removeIf(r -> r.stream().allMatch(String::isBlank));
        return rows;
    }
}
