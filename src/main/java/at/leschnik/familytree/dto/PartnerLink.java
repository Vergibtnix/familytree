package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class PartnerLink {
    private final Person person;
    private final PartnershipType type;

    public String getCss() {
        return type == null ? "married" : type.name().toLowerCase();
    }

    public String getLabel() {
        return type == null ? PartnershipType.MARRIED.getLabel() : type.getLabel();
    }
}