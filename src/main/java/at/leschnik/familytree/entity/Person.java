package at.leschnik.familytree.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.Setter;

import java.time.LocalDate;
import java.util.UUID;

@Entity
@Getter
@Setter
@Table(name = "persons")
public class Person {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    private String firstName;

    private String lastName;

    @Enumerated(EnumType.STRING)
    private Gender gender;

    private LocalDate birthDate;

    private LocalDate deathDate;

    private String birthPlace;

    private String imagePath;

    private String occupation;

    @Column(length = 5000)
    private String notes;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "father_id")
    private Person father;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "mother_id")
    private Person mother;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "family_tree_id")
    private FamilyTree familyTree;

    public String getFullName() {
        return ((firstName == null ? "" : firstName) + " " + (lastName == null ? "" : lastName)).trim();
    }

    public String getInitials() {
        String f = firstName == null || firstName.isBlank() ? "" : firstName.substring(0, 1);
        String l = lastName == null || lastName.isBlank() ? "" : lastName.substring(0, 1);
        return (f + l).toUpperCase();
    }

    public boolean isDeceased() {
        return deathDate != null;
    }

    public String getLifeSpan() {
        String b = birthDate == null ? null : String.valueOf(birthDate.getYear());
        String d = deathDate == null ? null : String.valueOf(deathDate.getYear());
        if (b != null && d != null) return b + " – " + d;
        if (b != null) return "* " + b;
        if (d != null) return "† " + d;
        return "";
    }

    public String getGenderCss() {
        return gender == null ? "other" : gender.name().toLowerCase();
    }

    public String getStepParentLabel() {
        if (gender == Gender.FEMALE) return "Stiefmutter";
        if (gender == Gender.MALE) return "Stiefvater";
        return "Stiefelternteil";
    }
}