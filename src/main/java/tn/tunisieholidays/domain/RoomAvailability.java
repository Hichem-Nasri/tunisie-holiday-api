package tn.tunisieholidays.domain;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import jakarta.persistence.EmbeddedId;
import jakarta.persistence.Entity;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.io.Serializable;
import java.time.LocalDate;

/**
 * Nombre de chambres mises en vente pour un type de chambre à une date donnée, en remplacement du stock habituel
 * (0 = fermé à la vente).
 */
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "room_availability")
public class RoomAvailability {

    @EmbeddedId
    private Key id;

    @Column(nullable = false)
    private int available;

    @Getter
    @NoArgsConstructor
    @AllArgsConstructor
    @EqualsAndHashCode
    @Embeddable
    public static class Key implements Serializable {

        @Column(name = "room_type_id")
        private Long roomTypeId;

        private LocalDate day;
    }
}
