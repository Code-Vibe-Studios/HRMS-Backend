package com.hrms.modules.attendance.repository;

import com.hrms.modules.attendance.entity.AttendanceEntity;
import com.hrms.modules.attendance.repository.projection.AttendanceAggregateProjection;
import com.hrms.modules.attendance.repository.projection.AttendanceDaywiseAggregateProjection;
import com.hrms.modules.attendance.repository.projection.AttendanceMonthlyAggregateProjection;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Stream;

public interface AttendanceRepository extends JpaRepository<AttendanceEntity, UUID> {

    Optional<AttendanceEntity> findByUserIdAndAttendanceDate(String userId, LocalDate attendanceDate);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AttendanceEntity a where a.userId = :userId and a.attendanceDate = :attendanceDate")
    Optional<AttendanceEntity> findByUserIdAndAttendanceDateForUpdate(
            @Param("userId") String userId,
            @Param("attendanceDate") LocalDate attendanceDate
    );

    List<AttendanceEntity> findAllByUserIdOrderByAttendanceDateDesc(String userId);

    List<AttendanceEntity> findAllByUserIdAndAttendanceDateBetweenOrderByAttendanceDateDesc(
            String userId,
            LocalDate fromDate,
            LocalDate toDate
    );

    List<AttendanceEntity> findAllByAttendanceDateOrderByUserIdAsc(LocalDate attendanceDate);

    List<AttendanceEntity> findAllByUserIdOrderByAttendanceDateDescCreatedAtDesc(String userId);

    List<AttendanceEntity> findAllByUserIdAndAttendanceDateOrderByCreatedAtDesc(String userId, LocalDate attendanceDate);

    List<AttendanceEntity> findTop7ByUserIdOrderByAttendanceDateDescCreatedAtDesc(String userId);

    long countByAttendanceDate(LocalDate attendanceDate);

    long countByAttendanceDateAndUserIdIn(LocalDate attendanceDate, Collection<String> userIds);

    @Query(
            value = """
                    select coalesce(sum(case when a.status = 'PRESENT' then 1 else 0 end), 0) as presentCount,
                           coalesce(sum(case when a.status = 'ABSENT' then 1 else 0 end), 0) as absentCount,
                           coalesce(sum(case when a.status = 'HALF_DAY' then 1 else 0 end), 0) as halfDayCount,
                           count(*) as totalCount
                    from attendance a
                    where a.user_id in (:userIds)
                      and a.date between :fromDate and :toDate
                    """,
            nativeQuery = true
    )
    AttendanceAggregateProjection aggregateAttendanceBetweenDatesForUsers(
            @Param("userIds") Collection<String> userIds,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query(
            value = """
                    select a.date as attendanceDate,
                           a.user_id as userId,
                           sum(case when a.status = 'PRESENT' then 1 else 0 end) as presentCount,
                           sum(case when a.status = 'ABSENT' then 1 else 0 end) as absentCount,
                           sum(case when a.status = 'HALF_DAY' then 1 else 0 end) as halfDayCount,
                           count(*) as totalCount
                    from attendance a
                    where a.user_id in (:userIds)
                      and a.date between :fromDate and :toDate
                    group by a.date, a.user_id
                    order by a.date asc, a.user_id asc
                    """,
            nativeQuery = true
    )
    Stream<AttendanceDaywiseAggregateProjection> streamDaywiseBetweenDatesForUsers(
            @Param("userIds") Collection<String> userIds,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query(
            value = """
                    select a.user_id as userId,
                           date_format(a.date, '%Y-%m') as monthLabel,
                           sum(case when a.status = 'PRESENT' then 1 else 0 end) as presentCount,
                           sum(case when a.status = 'ABSENT' then 1 else 0 end) as absentCount,
                           sum(case when a.status = 'HALF_DAY' then 1 else 0 end) as halfDayCount,
                           count(*) as totalCount
                    from attendance a
                    where a.user_id = :userId
                      and a.date between :fromDate and :toDate
                    group by a.user_id, date_format(a.date, '%Y-%m')
                    order by date_format(a.date, '%Y-%m') asc
                    """,
            nativeQuery = true
    )
    Stream<AttendanceMonthlyAggregateProjection> streamMonthlyByUserBetweenDates(
            @Param("userId") String userId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query(
            value = """
                    select a.user_id as userId,
                           date_format(a.date, '%Y-%m') as monthLabel,
                           sum(case when a.status = 'PRESENT' then 1 else 0 end) as presentCount,
                           sum(case when a.status = 'ABSENT' then 1 else 0 end) as absentCount,
                           sum(case when a.status = 'HALF_DAY' then 1 else 0 end) as halfDayCount,
                           count(*) as totalCount
                    from attendance a
                    where a.user_id in (:userIds)
                      and a.date between :fromDate and :toDate
                    group by a.user_id, date_format(a.date, '%Y-%m')
                    order by date_format(a.date, '%Y-%m') asc, a.user_id asc
                    """,
            nativeQuery = true
    )
    Stream<AttendanceMonthlyAggregateProjection> streamMonthlyByUsersBetweenDates(
            @Param("userIds") Collection<String> userIds,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );
}
