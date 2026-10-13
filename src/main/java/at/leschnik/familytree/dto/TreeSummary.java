package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.FamilyTree;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public class TreeSummary {
    private final FamilyTree tree;
    private final long personCount;
}