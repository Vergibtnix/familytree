package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Person;
import lombok.AllArgsConstructor;
import lombok.Getter;

/** Eine Person in der Mittelreihe (Fokusperson oder Partner) samt ihren Vorfahren. */
@Getter
@AllArgsConstructor
public class FocusColumn {
    private final Person person;
    /** Verbindung zur vorherigen Spalte; bei der Fokusperson null. */
    private final PartnerLink link;
    private final AncestorNode ancestors;
}