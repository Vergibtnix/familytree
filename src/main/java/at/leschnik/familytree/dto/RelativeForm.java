package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Gender;
import at.leschnik.familytree.entity.PartnershipType;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.UUID;

@Getter
@Setter
public class RelativeForm {

    @NotNull
    private RelationKind relation;

    /** Gesetzt, wenn eine bereits vorhandene Person verbunden werden soll. */
    private UUID existingId;

    /** true = trotz ähnlicher Person neu anlegen. */
    private boolean force;

    private String firstName;

    private String lastName;

    private Gender gender;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate birthDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate deathDate;

    private String birthPlace;

    private PartnershipType partnershipType = PartnershipType.MARRIED;
}