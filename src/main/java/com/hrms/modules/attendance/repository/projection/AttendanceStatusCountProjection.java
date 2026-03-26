package com.hrms.modules.attendance.repository.projection;

import com.hrms.common.enums.AttendanceStatus;

public interface AttendanceStatusCountProjection {

    AttendanceStatus getStatus();

    long getCount();
}
