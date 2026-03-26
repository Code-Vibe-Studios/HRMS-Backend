package com.hrms.modules.imports.service;

import com.hrms.common.enums.Role;
import com.hrms.modules.imports.model.BulkImportRow;
import com.hrms.modules.imports.model.RawImportRow;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Pattern;

@Component
public class BulkImportRowMapper {

    private static final Logger log = LoggerFactory.getLogger(BulkImportRowMapper.class);
    private static final Pattern EMAIL_PATTERN =
            Pattern.compile("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$");
    private static final Clock UTC_CLOCK = Clock.systemUTC();

    public BulkImportRow map(RawImportRow rawRow) {
        Map<String, String> values = rawRow.values();

        String fullName = requireValue(values, "fullName");
        if (fullName.length() < 2) {
            throw new IllegalArgumentException("fullName must be at least 2 characters");
        }

        String email = requireValue(values, "email").toLowerCase(Locale.ROOT);
        if (!EMAIL_PATTERN.matcher(email).matches()) {
            throw new IllegalArgumentException("email must be valid");
        }

        LocalDate joiningDate = parseJoiningDate(requireValue(values, "joiningDate"));
        if (joiningDate.isAfter(LocalDate.now(UTC_CLOCK))) {
            throw new IllegalArgumentException("joiningDate cannot be in the future");
        }

        Role role = parseRole(requireValue(values, "role"));
        String designation = requireValue(values, "designation");
        YearMonth month = parseMonth(requireValue(values, "month"), joiningDate);
        int present = parsePositiveInteger(values, "present");
        int absent = parsePositiveInteger(values, "absent");
        int halfDay = parsePositiveInteger(values, "halfDay");
        int total = parsePositiveInteger(values, "total");

        int computedTotal = present + absent + halfDay;
        if (computedTotal != total) {
            log.warn(
                    "Bulk import row {} has mismatched monthly attendance totals for email {}: present={}, absent={}, halfDay={}, total={}, computedTotal={}",
                    rawRow.rowNumber(),
                    email,
                    present,
                    absent,
                    halfDay,
                    total,
                    computedTotal
            );
        }

        if (YearMonth.from(joiningDate).isAfter(month)) {
            throw new IllegalArgumentException("joiningDate cannot be after the import month");
        }

        return new BulkImportRow(
                rawRow.rowNumber(),
                fullName,
                email,
                joiningDate,
                role,
                designation,
                month,
                present,
                absent,
                halfDay,
                total
        );
    }

    private String requireValue(Map<String, String> values, String key) {
        String value = values.get(key);
        if (value == null || value.trim().isEmpty()) {
            throw new IllegalArgumentException(key + " is required");
        }
        return value.trim();
    }

    private LocalDate parseJoiningDate(String value) {
        try {
            return LocalDate.parse(value);
        } catch (Exception exception) {
            throw new IllegalArgumentException("joiningDate must be in YYYY-MM-DD format");
        }
    }

    private YearMonth parseMonth(String value, LocalDate joiningDate) {
        YearMonth month;
        try {
            month = YearMonth.parse(value);
        } catch (Exception exception) {
            throw new IllegalArgumentException("month must be in YYYY-MM format");
        }

        YearMonth currentMonth = YearMonth.now(UTC_CLOCK);
        YearMonth earliestAllowedMonth = YearMonth.of(currentMonth.getYear() - 1, 1);
        if (month.isBefore(earliestAllowedMonth) || month.isAfter(currentMonth)) {
            throw new IllegalArgumentException(
                    "month must be between %s and %s".formatted(earliestAllowedMonth, currentMonth)
            );
        }

        if (YearMonth.from(joiningDate).isAfter(month)) {
            throw new IllegalArgumentException("joiningDate cannot be after the import month");
        }

        return month;
    }

    private Role parseRole(String value) {
        try {
            Role role = Role.valueOf(value.toUpperCase(Locale.ROOT));
            if (role != Role.EMPLOYEE && role != Role.HR) {
                throw new IllegalArgumentException("role must be EMPLOYEE or HR");
            }
            return role;
        } catch (IllegalArgumentException exception) {
            throw new IllegalArgumentException("role must be EMPLOYEE or HR");
        }
    }

    private int parsePositiveInteger(Map<String, String> values, String key) {
        String value = requireValue(values, key);
        try {
            int parsed = Integer.parseInt(value);
            if (parsed < 0) {
                throw new IllegalArgumentException(key + " cannot be negative");
            }
            return parsed;
        } catch (NumberFormatException exception) {
            throw new IllegalArgumentException(key + " must be an integer");
        }
    }
}
