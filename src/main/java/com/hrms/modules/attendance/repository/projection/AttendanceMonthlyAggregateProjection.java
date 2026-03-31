package com.hrms.modules.attendance.repository.projection;

public interface AttendanceMonthlyAggregateProjection {

    String getUserId();

    String getMonthLabel();

    long getPresentCount();

    long getAbsentCount();

    long getHalfDayCount();

    long getTotalCount();
}
