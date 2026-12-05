package tn.tunisieholidays.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import tn.tunisieholidays.domain.Hotel;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface HotelRepository extends JpaRepository<Hotel, Long> {

    @Query("""
            select h from Hotel h join fetch h.destination d
            where lower(h.name) like lower(concat('%', :q, '%'))
               or lower(d.name) like lower(concat('%', :q, '%'))
            order by h.name
            """)
    List<Hotel> search(@Param("q") String q);

    @Query("select h from Hotel h join fetch h.destination left join fetch h.owner order by h.name")
    List<Hotel> findAllWithDestination();

    @Query("select h from Hotel h join fetch h.destination where h.owner.id = :ownerId order by h.name")
    List<Hotel> findByOwner(@Param("ownerId") Long ownerId);

    @Query("select h from Hotel h join fetch h.destination where h.id = :id and h.owner.id = :ownerId")
    Optional<Hotel> findOwned(@Param("id") Long id, @Param("ownerId") Long ownerId);

    @Query("select h from Hotel h join fetch h.destination left join fetch h.owner where h.id = :id")
    Optional<Hotel> findDetailed(@Param("id") Long id);

    @Query("""
            select h.id from Hotel h join h.owner o
            where h.status = tn.tunisieholidays.domain.HotelStatus.PUBLISHED
              and o.status = tn.tunisieholidays.domain.PartnerStatus.ACTIVE
              and h.destination.id in :destinationIds
            """)
    List<Long> findPublishedIdsByDestinations(@Param("destinationIds") Collection<Long> destinationIds);
}
