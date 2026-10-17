package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Gender;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Getter;
import lombok.Setter;
import org.springframework.format.annotation.DateTimeFormat;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Getter
@Setter
public class PersonForm {

    private UUID id;

    @NotBlank(message = "Bitte einen Vornamen eingeben")
    private String firstName;

    @NotBlank(message = "Bitte einen Nachnamen eingeben")
    private String lastName;

    private Gender gender;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate birthDate;

    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE)
    private LocalDate deathDate;

    private String birthPlace;

    private String occupation;

    @Size(max = 5000)
    private String notes;

    private UUID fatherId;

    private UUID motherId;

    /** Stiefeltern: Partner des Vaters bzw. der Mutter, die nicht die leiblichen Eltern sind. */
    private UUID stepFatherId;

    private UUID stepMotherId;

    /** Neuer Partner, der beim Speichern verbunden wird. */
    private UUID partnerId;

    private PartnershipType partnershipType = PartnershipType.MARRIED;

    /** Alle Kinder dieser Person. */
    private List<UUID> childIds = new ArrayList<>();

    /** true = trotz ähnlicher Person neu anlegen. */
    private boolean force;

    public static PersonForm from(Person p, List<UUID> childIds) {
        PersonForm f = new PersonForm();
        f.id = p.getId();
        f.firstName = p.getFirstName();
        f.lastName = p.getLastName();
        f.gender = p.getGender();
        f.birthDate = p.getBirthDate();
        f.deathDate = p.getDeathDate();
        f.birthPlace = p.getBirthPlace();
        f.occupation = p.getOccupation();
        f.notes = p.getNotes();
        f.fatherId = p.getFather() == null ? null : p.getFather().getId();
        f.motherId = p.getMother() == null ? null : p.getMother().getId();
        f.childIds = childIds;
        return f;
    }
}