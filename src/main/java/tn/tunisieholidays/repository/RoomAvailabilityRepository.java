package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.RoomAvailability;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;

public interface RoomAvailabilityRepository extends JpaRepository<RoomAvailability, RoomAvailability.Key> {

    @Query("""
            select a from RoomAvailability a
            where a.id.roomTypeId in :ids and a.id.day >= :from and a.id.day < :to
            """)
    List<RoomAvailability> findInRange(@Param("ids") Collection<Long> ids, @Param("from") LocalDate from,
                                       @Param("to") LocalDate to);

    @Modifying
    @Query("delete from RoomAvailability a where a.id.roomTypeId = :id and a.id.day >= :from and a.id.day <= :to")
    int deleteRange(@Param("id") Long roomTypeId, @Param("from") LocalDate from, @Param("to") LocalDate to);
}
