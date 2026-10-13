package at.leschnik.familytree.dto;

import lombok.AllArgsConstructor;
import lombok.Getter;

import java.util.List;
import java.util.Set;
import java.util.UUID;

@Getter
@AllArgsConstructor
public class FamilyView {

    private final List<FocusColumn> columns;
    private final List<TreeNode> children;
    private final Set<UUID> visibleIds;

    public int getVisibleCount() {
        return visibleIds.size();
    }

    /** Spaltenraster für die Mittelreihe: gleich breite Personenspalten, dazwischen schmale Verbindungen. */
    public String getGridColumns() {
        StringBuilder sb = new StringBuilder();
        for (int i = 0; i < columns.size(); i++) {
            if (i > 0) sb.append(" 44px ");
            sb.append("1fr");
        }
        return sb.toString();
    }
}