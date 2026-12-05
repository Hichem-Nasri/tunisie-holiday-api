package tn.tunisieholidays.repository;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.HotelStatus;
import tn.tunisieholidays.domain.PartnerStatus;
import tn.tunisieholidays.domain.RoomType;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface RoomTypeRepository extends JpaRepository<RoomType, Long> {

    @Query("select r from RoomType r where r.hotel.id = :hotelId order by r.capacity, r.price")
    List<RoomType> findByHotelId(@Param("hotelId") Long hotelId);

    @Query("""
            select r from RoomType r join r.hotel h
            where r.id = :id and h.id = :hotelId and h.owner.id = :ownerId
            """)
    Optional<RoomType> findOwned(@Param("id") Long id, @Param("hotelId") Long hotelId, @Param("ownerId") Long ownerId);

    @Query("""
            select distinct r from RoomType r join fetch r.hotel h join fetch h.destination join fetch h.owner o
            left join fetch r.ratePeriods
            where r.active = true and h.status = :status and o.status = :partnerStatus and h.id in :hotelIds
            """)
    List<RoomType> findBookable(@Param("hotelIds") Collection<Long> hotelIds, @Param("status") HotelStatus status,
                                @Param("partnerStatus") PartnerStatus partnerStatus);

    @Query("""
            select r from RoomType r join fetch r.hotel h join fetch h.destination join fetch h.owner o
            where r.active = true and r.quantity > 0 and h.status = :status and o.status = :partnerStatus
            order by r.price
            """)
    List<RoomType> findPublishedOrderByPrice(@Param("status") HotelStatus status,
                                             @Param("partnerStatus") PartnerStatus partnerStatus);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select r from RoomType r where r.id = :id")
    Optional<RoomType> lockById(@Param("id") Long id);
}
