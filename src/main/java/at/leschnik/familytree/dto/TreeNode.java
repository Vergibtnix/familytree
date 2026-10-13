package at.leschnik.familytree.dto;

import at.leschnik.familytree.entity.Person;
import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class TreeNode {
    private final Person person;
    private final List<PartnerLink> partners;
    private final List<TreeNode> children;
}