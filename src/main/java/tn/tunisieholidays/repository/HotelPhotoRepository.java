package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.HotelPhoto;

import java.util.Collection;
import java.util.List;

public interface HotelPhotoRepository extends JpaRepository<HotelPhoto, Long> {

    @Query("select p from HotelPhoto p left join fetch p.roomType where p.hotel.id = :hotelId order by p.main desc, p.sortOrder, p.id")
    List<HotelPhoto> findByHotelId(@Param("hotelId") Long hotelId);

    @Query("select p from HotelPhoto p left join fetch p.roomType where p.hotel.id in :hotelIds order by p.main desc, p.sortOrder, p.id")
    List<HotelPhoto> findByHotelIds(@Param("hotelIds") Collection<Long> hotelIds);

    long countByHotelId(Long hotelId);
}
