package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Gender;
import at.leschnik.familytree.entity.PartnershipType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;

@Getter
@Setter
public class RelativeForm {

    @NotNull
    private RelationKind relation;

    @NotBlank(message = "Bitte einen Vornamen eingeben")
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