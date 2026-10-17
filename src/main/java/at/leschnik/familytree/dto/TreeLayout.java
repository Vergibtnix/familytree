package at.leschnik.familytree.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;

@Getter
@AllArgsConstructor
public class TreeLayout {
    private final List<PlacedPerson> nodes;
    private final List<TreeLine> lines;
    private final int width;
    private final int height;

    public static TreeLayout empty() {
        return new TreeLayout(List.of(), List.of(), 0, 0);
    }
}