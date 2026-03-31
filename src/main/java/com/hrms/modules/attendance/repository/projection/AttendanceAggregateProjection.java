package com.hrms.modules.attendance.repository.projection;

public interface AttendanceAggregateProjection {

    long getPresentCount();

    long getAbsentCount();

    long getHalfDayCount();

    long getTotalCount();
}
