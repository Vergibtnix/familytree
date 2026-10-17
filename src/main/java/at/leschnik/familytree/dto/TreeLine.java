package at.leschnik.familytree.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class TreeLine {
    /** SVG-Pfad */
    private final String d;
    /** parent, married, partner oder former */
    private final String css;
}