package com.hrms.modules.attendance.repository.projection;

import java.time.LocalDate;

public interface AttendanceDaywiseAggregateProjection {

    LocalDate getAttendanceDate();

    String getUserId();

    long getPresentCount();

    long getAbsentCount();

    long getHalfDayCount();

    long getTotalCount();
}
