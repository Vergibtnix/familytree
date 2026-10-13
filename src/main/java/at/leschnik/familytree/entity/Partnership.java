package at.leschnik.familytree.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name = "partnerships")
public class Partnership {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "person_a_id")
    private Person personA;

    @ManyToOne(optional = false, fetch = FetchType.LAZY)
    @JoinColumn(name = "person_b_id")
    private Person personB;

    @Enumerated(EnumType.STRING)
    private PartnershipType type = PartnershipType.MARRIED;

    private LocalDate startDate;

    private LocalDate endDate;

    public Person otherThan(UUID personId) {
        return personA.getId().equals(personId) ? personB : personA;
    }
}