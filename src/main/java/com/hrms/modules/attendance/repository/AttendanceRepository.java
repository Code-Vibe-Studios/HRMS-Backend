package com.hrms.modules.attendance.repository;

import com.hrms.modules.attendance.entity.AttendanceEntity;
import com.hrms.modules.attendance.repository.projection.AttendanceStatusCountProjection;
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

public interface AttendanceRepository extends JpaRepository<AttendanceEntity, UUID> {

    Optional<AttendanceEntity> findByUserIdAndDate(String userId, LocalDate date);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from AttendanceEntity a where a.userId = :userId and a.date = :date")
    Optional<AttendanceEntity> findByUserIdAndDateForUpdate(
            @Param("userId") String userId,
            @Param("date") LocalDate date
    );

    List<AttendanceEntity> findAllByUserIdOrderByDateDesc(String userId);

    List<AttendanceEntity> findAllByUserIdAndDateBetweenOrderByDateDesc(
            String userId,
            LocalDate fromDate,
            LocalDate toDate
    );

    List<AttendanceEntity> findAllByDateOrderByUserIdAsc(LocalDate date);

    List<AttendanceEntity> findAllByUserIdOrderByDateDescCreatedAtDesc(String userId);

    List<AttendanceEntity> findAllByUserIdAndDateOrderByCreatedAtDesc(String userId, LocalDate date);

    List<AttendanceEntity> findTop7ByUserIdOrderByDateDescCreatedAtDesc(String userId);

    long countByDate(LocalDate date);

    long countByDateAndUserIdIn(LocalDate date, Collection<String> userIds);

    @Query("""
            select a.status as status, count(a) as count
            from AttendanceEntity a
            where a.userId = :userId
              and a.date between :fromDate and :toDate
            group by a.status
            """)
    List<AttendanceStatusCountProjection> countByStatusBetweenDatesForUser(
            @Param("userId") String userId,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query("""
            select a.status as status, count(a) as count
            from AttendanceEntity a
            where a.userId in :userIds
              and a.date between :fromDate and :toDate
            group by a.status
            """)
    List<AttendanceStatusCountProjection> countByStatusBetweenDatesForUsers(
            @Param("userIds") Collection<String> userIds,
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );

    @Query("""
            select a.status as status, count(a) as count
            from AttendanceEntity a
            where a.date between :fromDate and :toDate
            group by a.status
            """)
    List<AttendanceStatusCountProjection> countByStatusBetweenDates(
            @Param("fromDate") LocalDate fromDate,
            @Param("toDate") LocalDate toDate
    );
}
