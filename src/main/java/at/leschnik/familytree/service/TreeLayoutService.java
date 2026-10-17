package at.leschnik.familytree.service;

import at.leschnik.familytree.dto.PlacedPerson;
import at.leschnik.familytree.dto.TreeLayout;
import at.leschnik.familytree.dto.TreeLine;
import at.leschnik.familytree.entity.Partnership;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import at.leschnik.familytree.repository.PartnershipRepository;
import at.leschnik.familytree.repository.PersonRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.*;
import java.util.stream.Collectors;

/**
 * Berechnet das Layout des gesamten Stammbaums:
 * Generationen (Zeilen), Position jeder Karte und alle Verbindungslinien.
 * Linien bekommen eigene Spuren, damit sie sich nicht überlagern und möglichst nicht kreuzen.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TreeLayoutService {

    private static final int CARD_W = 196;
    private static final int CARD_H = 72;
    private static final int UNION_GAP = 48;
    private static final int UNIT_GAP = 44;
    private static final int PAD = 60;
    private static final int SPAN = CARD_W + UNION_GAP;

    /** Abstand zwischen zwei waagerechten Linien. */
    private static final int LANE = 14;
    /** Abstand der ersten Spur unter den Eltern. */
    private static final int BUS_START = 26;
    /** Mindestlänge der letzten Senkrechten zum Kind. */
    private static final int DROP_MIN = 30;
    private static final int MIN_GAP = 84;
    private static final int ARC_BASE = 16;
    private static final int ARC_SIDE = 30;

    private final PersonRepository personRepository;
    private final PartnershipRepository partnershipRepository;

    // ------------------------------------------------------------------
    // Hilfsklassen
    // ------------------------------------------------------------------

    /** Eine Gruppe von Partnern, die nebeneinander stehen (oder eine einzelne Person). */
    private static final class Unit {
        final List<Person> members;
        final int gen;
        double left;

        Unit(List<Person> members, int gen) {
            this.members = members;
            this.gen = gen;
        }

        int width() {
            return members.size() * CARD_W + (members.size() - 1) * UNION_GAP;
        }

        int offsetOf(UUID id) {
            for (int i = 0; i < members.size(); i++) {
                if (members.get(i).getId().equals(id)) return i * SPAN;
            }
            return 0;
        }

        double centerOf(UUID id) {
            return left + offsetOf(id) + CARD_W / 2.0;
        }
    }

    /** Eltern + gemeinsame Kinder (eine Familie im Sinne der Linien). */
    private static final class Family {
        Person father;
        Person mother;
        final List<Person> children = new ArrayList<>();
        /** Zeile der (unteren) Eltern */
        int row;
        /** Eltern stehen direkt nebeneinander und sind verbunden */
        boolean union;
        /** {x, Zeile der Eltern, Art: 0 = Kartenunterkante, 1 = Ehe-Linie, 2 = andere Partner-Linie} */
        final List<int[]> anchors = new ArrayList<>();
        final List<Integer> drops = new ArrayList<>();
        int min;
        int max;
        int lane = -1;
        boolean straight;
    }

    /** Bogen über den Karten für Partner, die nicht nebeneinander stehen. */
    private static final class Arc {
        final int row;
        final int x1;
        final int x2;
        final int leftTop;
        final int rightTop;
        final PartnershipType type;
        int lane;

        Arc(int row, int x1, int x2, int leftRow, int rightRow, PartnershipType type) {
            this.row = row;
            this.x1 = x1;
            this.x2 = x2;
            this.leftTop = leftRow;
            this.rightTop = rightRow;
            this.type = type;
        }
    }

    // ------------------------------------------------------------------
    // Layout
    // ------------------------------------------------------------------

    public TreeLayout layout(UUID treeId) {
        List<Person> persons = personRepository.findByFamilyTreeIdOrderByLastNameAscFirstNameAsc(treeId);
        if (persons.isEmpty()) return TreeLayout.empty();

        List<Partnership> partnerships = partnershipRepository.findAllInTree(treeId);

        Map<UUID, List<Person>> childrenOf = new HashMap<>();
        for (Person c : persons) {
            for (UUID parentId : parentIds(c)) {
                childrenOf.computeIfAbsent(parentId, k -> new ArrayList<>()).add(c);
            }
        }

        Map<UUID, Integer> gen = generations(persons, partnerships, childrenOf);
        Map<UUID, Unit> unitOf = new HashMap<>();
        List<Unit> units = buildUnits(persons, partnerships, gen, unitOf);

        int maxGen = units.stream().mapToInt(u -> u.gen).max().orElse(0);
        int rows = maxGen + 1;
        List<List<Unit>> unitRows = new ArrayList<>();
        for (int i = 0; i < rows; i++) unitRows.add(new ArrayList<>());
        units.forEach(u -> unitRows.get(u.gen).add(u));

        // --- waagerechte Positionen ---
        unitRows.forEach(row -> pack(row, null));

        for (int iteration = 0; iteration < 6; iteration++) {
            for (int g = 1; g <= maxGen; g++) {
                List<Unit> row = unitRows.get(g);
                Map<Unit, Double> desired = new HashMap<>();
                for (Unit u : row) {
                    Double d = desiredFromParents(u, unitOf);
                    if (d != null) desired.put(u, d);
                }
                row.sort(Comparator.comparingDouble((Unit u) -> desired.getOrDefault(u, u.left)));
                pack(row, desired);
            }
            for (int g = maxGen - 1; g >= 0; g--) {
                List<Unit> row = unitRows.get(g);
                Map<Unit, Double> desired = new HashMap<>();
                for (Unit u : row) {
                    Double d = desiredFromChildren(u, childrenOf, unitOf);
                    if (d != null) desired.put(u, d);
                }
                pack(row, desired);
            }
        }

        double minLeft = units.stream().mapToDouble(u -> u.left).min().orElse(0);
        double shift = PAD - minLeft;

        Map<UUID, Integer> xOf = new HashMap<>();
        Map<UUID, Integer> rowOf = new HashMap<>();
        int maxRight = 0;
        for (Unit u : units) {
            for (Person m : u.members) {
                int x = (int) Math.round(u.left + shift + u.offsetOf(m.getId()));
                xOf.put(m.getId(), x);
                rowOf.put(m.getId(), u.gen);
                maxRight = Math.max(maxRight, x + CARD_W);
            }
        }

        // --- Linien planen (Spuren, Anker, Bögen) ---
        Map<String, PartnershipType> typeOf = new HashMap<>();
        for (Partnership pt : partnerships) {
            typeOf.put(pairKey(pt.getPersonA().getId(), pt.getPersonB().getId()),
                    pt.getType() == null ? PartnershipType.MARRIED : pt.getType());
        }

        List<Family> families = buildFamilies(persons, xOf, rowOf, typeOf);
        placeDrops(families, xOf);
        int[] busLanes = assignLanes(families, rows);

        List<Arc> arcs = buildArcs(partnerships, xOf, rowOf);
        int[] arcLanes = assignArcLanes(arcs, rows);

        // --- senkrechte Positionen: Zeilenabstand wächst mit der Zahl der Spuren ---
        int[] rowTop = new int[rows];
        rowTop[0] = PAD + arcSpace(arcLanes[0]);
        for (int r = 1; r < rows; r++) {
            int gap = Math.max(MIN_GAP,
                    BUS_START + Math.max(busLanes[r - 1] - 1, 0) * LANE + DROP_MIN + arcSpace(arcLanes[r]));
            rowTop[r] = rowTop[r - 1] + CARD_H + gap;
        }

        List<PlacedPerson> nodes = new ArrayList<>();
        for (Person p : persons) {
            nodes.add(new PlacedPerson(p, xOf.get(p.getId()), rowTop[rowOf.get(p.getId())],
                    p.getFather() != null, p.getMother() != null));
        }

        List<TreeLine> lines = new ArrayList<>();
        addPartnerLines(partnerships, xOf, rowOf, rowTop, lines);
        addArcLines(arcs, rowTop, lines);
        addFamilyLines(families, xOf, rowOf, rowTop, lines);

        int width = maxRight + PAD;
        int height = rowTop[rows - 1] + CARD_H + PAD + 16;
        return new TreeLayout(nodes, lines, width, height);
    }

    // ------------------------------------------------------------------
    // Generationen
    // ------------------------------------------------------------------

    private Map<UUID, Integer> generations(List<Person> persons, List<Partnership> partnerships,
                                           Map<UUID, List<Person>> childrenOf) {
        Map<UUID, Integer> gen = new HashMap<>();
        persons.forEach(p -> gen.put(p.getId(), 0));

        for (int pass = 0; pass < 100; pass++) {
            boolean changed = false;
            for (Person p : persons) {
                for (UUID parentId : parentIds(p)) {
                    Integer parentGen = gen.get(parentId);
                    if (parentGen != null && gen.get(p.getId()) < parentGen + 1) {
                        gen.put(p.getId(), parentGen + 1);
                        changed = true;
                    }
                }
            }
            for (Partnership pt : partnerships) {
                UUID a = pt.getPersonA().getId();
                UUID b = pt.getPersonB().getId();
                Integer ga = gen.get(a);
                Integer gb = gen.get(b);
                if (ga == null || gb == null || ga.equals(gb)) continue;
                int max = Math.max(ga, gb);
                gen.put(a, max);
                gen.put(b, max);
                changed = true;
            }
            if (!changed) break;
        }

        Set<UUID> partnered = new HashSet<>();
        for (Partnership pt : partnerships) {
            partnered.add(pt.getPersonA().getId());
            partnered.add(pt.getPersonB().getId());
        }
        for (Person p : persons) {
            if (p.getFather() == null && p.getMother() == null && !partnered.contains(p.getId())) {
                List<Person> kids = childrenOf.getOrDefault(p.getId(), List.of());
                if (!kids.isEmpty()) {
                    int minChild = kids.stream().mapToInt(c -> gen.get(c.getId())).min().orElse(1);
                    gen.put(p.getId(), Math.max(gen.get(p.getId()), minChild - 1));
                }
            }
        }
        return gen;
    }

    // ------------------------------------------------------------------
    // Partner-Gruppen
    // ------------------------------------------------------------------

    private List<Unit> buildUnits(List<Person> persons, List<Partnership> partnerships,
                                  Map<UUID, Integer> gen, Map<UUID, Unit> unitOf) {
        Map<UUID, UUID> root = new HashMap<>();
        persons.forEach(p -> root.put(p.getId(), p.getId()));

        Map<UUID, List<UUID>> adjacency = new HashMap<>();
        for (Partnership pt : partnerships) {
            UUID a = pt.getPersonA().getId();
            UUID b = pt.getPersonB().getId();
            if (!root.containsKey(a) || !root.containsKey(b)) continue;
            root.put(find(root, a), find(root, b));
            adjacency.computeIfAbsent(a, k -> new ArrayList<>()).add(b);
            adjacency.computeIfAbsent(b, k -> new ArrayList<>()).add(a);
        }

        Map<UUID, List<Person>> groups = new LinkedHashMap<>();
        for (Person p : persons) {
            groups.computeIfAbsent(find(root, p.getId()), k -> new ArrayList<>()).add(p);
        }

        List<Unit> units = new ArrayList<>();
        for (List<Person> component : groups.values()) {
            List<Person> ordered = chain(component, adjacency);
            int g = gen.get(ordered.get(0).getId());
            Unit unit = new Unit(ordered, g);
            units.add(unit);
            for (Person m : ordered) {
                unitOf.put(m.getId(), unit);
                gen.put(m.getId(), g);
            }
        }
        return units;
    }

    private static UUID find(Map<UUID, UUID> root, UUID x) {
        while (!root.get(x).equals(x)) {
            root.put(x, root.get(root.get(x)));
            x = root.get(x);
        }
        return x;
    }

    /** Bringt die Partner in eine Reihenfolge, in der Verbundene möglichst nebeneinander stehen. */
    private List<Person> chain(List<Person> component, Map<UUID, List<UUID>> adjacency) {
        if (component.size() == 1) return component;

        Map<UUID, Person> members = new HashMap<>();
        component.forEach(p -> members.put(p.getId(), p));

        List<Person> order = new ArrayList<>();
        Set<UUID> seen = new HashSet<>();
        while (order.size() < component.size()) {
            Person start = component.stream()
                    .filter(p -> !seen.contains(p.getId()))
                    .min(Comparator.comparingInt(p -> adjacency.getOrDefault(p.getId(), List.of()).size()))
                    .orElseThrow();
            Person current = start;
            while (current != null) {
                seen.add(current.getId());
                order.add(current);
                Person next = null;
                for (UUID n : adjacency.getOrDefault(current.getId(), List.of())) {
                    if (!seen.contains(n)) {
                        next = members.get(n);
                        break;
                    }
                }
                current = next;
            }
        }
        return order;
    }

    // ------------------------------------------------------------------
    // Waagerechte Positionen
    // ------------------------------------------------------------------

    private void pack(List<Unit> row, Map<Unit, Double> desired) {
        double previousRight = Double.NaN;
        for (Unit u : row) {
            double want = desired != null && desired.containsKey(u) ? desired.get(u) : u.left;
            double min = Double.isNaN(previousRight) ? want : previousRight + UNIT_GAP;
            u.left = Math.max(want, min);
            previousRight = u.left + u.width();
        }
    }

    private Double desiredFromParents(Unit unit, Map<UUID, Unit> unitOf) {
        double sum = 0;
        int count = 0;
        for (Person m : unit.members) {
            double parentSum = 0;
            int parentCount = 0;
            for (UUID parentId : parentIds(m)) {
                Unit parentUnit = unitOf.get(parentId);
                if (parentUnit != null) {
                    parentSum += parentUnit.centerOf(parentId);
                    parentCount++;
                }
            }
            if (parentCount > 0) {
                sum += parentSum / parentCount - unit.offsetOf(m.getId()) - CARD_W / 2.0;
                count++;
            }
        }
        return count == 0 ? null : sum / count;
    }

    private Double desiredFromChildren(Unit unit, Map<UUID, List<Person>> childrenOf, Map<UUID, Unit> unitOf) {
        Set<UUID> seen = new HashSet<>();
        double sum = 0;
        int count = 0;
        for (Person m : unit.members) {
            for (Person child : childrenOf.getOrDefault(m.getId(), List.of())) {
                if (seen.add(child.getId())) {
                    sum += unitOf.get(child.getId()).centerOf(child.getId());
                    count++;
                }
            }
        }
        return count == 0 ? null : sum / count - unit.width() / 2.0;
    }

    // ------------------------------------------------------------------
    // Familien: Anker, Endpunkte, Spuren
    // ------------------------------------------------------------------

    private List<Family> buildFamilies(List<Person> persons, Map<UUID, Integer> xOf,
                                       Map<UUID, Integer> rowOf, Map<String, PartnershipType> typeOf) {
        Map<String, Family> map = new LinkedHashMap<>();
        for (Person c : persons) {
            UUID f = idOf(c.getFather());
            UUID m = idOf(c.getMother());
            if (f == null && m == null) continue;
            if ((f != null && !xOf.containsKey(f)) || (m != null && !xOf.containsKey(m))) continue;
            Family fam = map.computeIfAbsent(f + "|" + m, k -> {
                Family x = new Family();
                x.father = c.getFather();
                x.mother = c.getMother();
                return x;
            });
            fam.children.add(c);
        }

        // Personen, deren Linien an der Kartenunterkante starten (mehrere Familien -> getrennte Startpunkte)
        Map<UUID, List<Family>> bottom = new HashMap<>();

        for (Family fam : map.values()) {
            int fr = fam.father == null ? -1 : rowOf.get(fam.father.getId());
            int mr = fam.mother == null ? -1 : rowOf.get(fam.mother.getId());
            fam.row = Math.max(fr, mr);

            if (fam.father != null && fam.mother != null && fr == mr) {
                int fx = xOf.get(fam.father.getId());
                int mx = xOf.get(fam.mother.getId());
                PartnershipType t = typeOf.get(pairKey(fam.father.getId(), fam.mother.getId()));
                if (Math.abs(fx - mx) == SPAN && t != null) {
                    fam.union = true;
                    fam.anchors.add(new int[]{
                            Math.min(fx, mx) + CARD_W + UNION_GAP / 2, fr,
                            t == PartnershipType.MARRIED ? 1 : 2});
                }
            }
            if (!fam.union) {
                if (fam.father != null) bottom.computeIfAbsent(fam.father.getId(), k -> new ArrayList<>()).add(fam);
                if (fam.mother != null) bottom.computeIfAbsent(fam.mother.getId(), k -> new ArrayList<>()).add(fam);
            }
        }

        for (Map.Entry<UUID, List<Family>> e : bottom.entrySet()) {
            UUID personId = e.getKey();
            List<Family> list = e.getValue();
            list.sort(Comparator.comparingDouble(fam -> averageChildCenter(fam, xOf)));
            int px = xOf.get(personId);
            int row = rowOf.get(personId);
            for (int i = 0; i < list.size(); i++) {
                list.get(i).anchors.add(new int[]{px + (i + 1) * CARD_W / (list.size() + 1), row, 0});
            }
        }
        return new ArrayList<>(map.values());
    }

    private double averageChildCenter(Family fam, Map<UUID, Integer> xOf) {
        return fam.children.stream()
                .mapToInt(c -> xOf.get(c.getId()) + CARD_W / 2)
                .average().orElse(0);
    }

    /** Endpunkte an den Kindern; werden seitlich verschoben, falls dort schon eine fremde Linie senkrecht läuft. */
    private void placeDrops(List<Family> families, Map<UUID, Integer> xOf) {
        int[] offsets = {0, 16, -16, 32, -32, 48, -48};
        for (Family fam : families) {
            for (Person c : fam.children) {
                int center = xOf.get(c.getId()) + CARD_W / 2;
                int chosen = center;
                for (int off : offsets) {
                    if (!blocked(center + off, fam, families)) {
                        chosen = center + off;
                        break;
                    }
                }
                fam.drops.add(chosen);
            }

            int mn = Integer.MAX_VALUE;
            int mx = Integer.MIN_VALUE;
            for (int[] a : fam.anchors) {
                mn = Math.min(mn, a[0]);
                mx = Math.max(mx, a[0]);
            }
            for (int d : fam.drops) {
                mn = Math.min(mn, d);
                mx = Math.max(mx, d);
            }
            fam.min = mn;
            fam.max = mx;
            fam.straight = fam.anchors.size() == 1 && fam.drops.size() == 1 && mn == mx;
        }
    }

    private boolean blocked(int x, Family self, List<Family> all) {
        for (Family other : all) {
            if (other == self || other.row != self.row) continue;
            for (int[] a : other.anchors) {
                if (Math.abs(a[0] - x) < 8) return true;
            }
        }
        return false;
    }

    /**
     * Verteilt die Familien einer Zeile auf übereinanderliegende Spuren.
     * Reihenfolge: wenige Kreuzungen. Wer sich nicht überlappt, teilt sich eine Spur.
     *
     * @return Anzahl der Spuren je Zeile
     */
    private int[] assignLanes(List<Family> families, int rows) {
        int[] laneCount = new int[rows];
        for (int r = 0; r < rows; r++) {
            final int row = r;
            List<Family> list = families.stream()
                    .filter(f -> f.row == row && !f.straight)
                    .sorted(Comparator.comparingInt(f -> f.min))
                    .collect(Collectors.toCollection(ArrayList::new));

            // Benachbarte tauschen, wenn dadurch weniger Linien einander schneiden
            for (int pass = 0; pass <= list.size(); pass++) {
                boolean swapped = false;
                for (int i = 0; i + 1 < list.size(); i++) {
                    Family a = list.get(i);
                    Family b = list.get(i + 1);
                    if (crossings(b, a) < crossings(a, b)) {
                        list.set(i, b);
                        list.set(i + 1, a);
                        swapped = true;
                    }
                }
                if (!swapped) break;
            }

            for (int i = 0; i < list.size(); i++) {
                Family f = list.get(i);
                int lane = 0;
                for (int j = 0; j < i; j++) {
                    Family earlier = list.get(j);
                    if (earlier.max + 6 >= f.min && earlier.min - 6 <= f.max) {
                        lane = Math.max(lane, earlier.lane + 1);
                    }
                }
                f.lane = lane;
                laneCount[row] = Math.max(laneCount[row], lane + 1);
            }
        }
        return laneCount;
    }

    /** Wie viele Kreuzungen entstehen, wenn "above" über "below" liegt? */
    private int crossings(Family above, Family below) {
        int n = 0;
        for (int d : above.drops) {
            if (inSpan(d, below)) n++;
        }
        for (int[] a : below.anchors) {
            if (inSpan(a[0], above)) n++;
        }
        return n;
    }

    private boolean inSpan(int x, Family f) {
        return x >= f.min - 1 && x <= f.max + 1;
    }

    // ------------------------------------------------------------------
    // Partner-Bögen
    // ------------------------------------------------------------------

    private List<Arc> buildArcs(List<Partnership> partnerships, Map<UUID, Integer> xOf, Map<UUID, Integer> rowOf) {
        List<Arc> arcs = new ArrayList<>();
        Map<String, Integer> used = new HashMap<>();

        for (Partnership pt : partnerships) {
            UUID a = pt.getPersonA().getId();
            UUID b = pt.getPersonB().getId();
            if (!xOf.containsKey(a) || !xOf.containsKey(b)) continue;

            int xa = xOf.get(a);
            int xb = xOf.get(b);
            int ra = rowOf.get(a);
            int rb = rowOf.get(b);
            if (ra == rb && Math.abs(xa - xb) == SPAN) continue;   // steht daneben: normale Linie

            boolean aLeft = xa < xb;
            int ka = used.merge(a + (aLeft ? "R" : "L"), 1, Integer::sum) - 1;
            int kb = used.merge(b + (aLeft ? "L" : "R"), 1, Integer::sum) - 1;

            int ax = xa + CARD_W / 2 + (aLeft ? ARC_SIDE + ka * 10 : -ARC_SIDE - ka * 10);
            int bx = xb + CARD_W / 2 + (aLeft ? -ARC_SIDE - kb * 10 : ARC_SIDE + kb * 10);

            PartnershipType type = pt.getType() == null ? PartnershipType.MARRIED : pt.getType();
            if (aLeft) arcs.add(new Arc(Math.min(ra, rb), ax, bx, ra, rb, type));
            else arcs.add(new Arc(Math.min(ra, rb), bx, ax, rb, ra, type));
        }
        return arcs;
    }

    /** Kurze (innere) Bögen liegen unten, längere darüber. */
    private int[] assignArcLanes(List<Arc> arcs, int rows) {
        int[] laneCount = new int[rows];
        for (int r = 0; r < rows; r++) {
            final int row = r;
            List<Arc> list = arcs.stream()
                    .filter(a -> a.row == row)
                    .sorted(Comparator.comparingInt(a -> a.x2 - a.x1))
                    .collect(Collectors.toCollection(ArrayList::new));
            for (int i = 0; i < list.size(); i++) {
                Arc arc = list.get(i);
                int lane = 0;
                for (int j = 0; j < i; j++) {
                    Arc other = list.get(j);
                    if (other.x2 + 4 >= arc.x1 && other.x1 - 4 <= arc.x2) {
                        lane = Math.max(lane, other.lane + 1);
                    }
                }
                arc.lane = lane;
                laneCount[row] = Math.max(laneCount[row], lane + 1);
            }
        }
        return laneCount;
    }

    private int arcSpace(int lanes) {
        return lanes == 0 ? 0 : ARC_BASE + (lanes - 1) * LANE + 10;
    }

    // ------------------------------------------------------------------
    // Linien zeichnen
    // ------------------------------------------------------------------

    private void addPartnerLines(List<Partnership> partnerships, Map<UUID, Integer> xOf,
                                 Map<UUID, Integer> rowOf, int[] rowTop, List<TreeLine> lines) {
        for (Partnership pt : partnerships) {
            UUID a = pt.getPersonA().getId();
            UUID b = pt.getPersonB().getId();
            if (!xOf.containsKey(a) || !xOf.containsKey(b)) continue;

            int xa = xOf.get(a);
            int xb = xOf.get(b);
            int ra = rowOf.get(a);
            int rb = rowOf.get(b);
            if (ra != rb || Math.abs(xa - xb) != SPAN) continue;

            PartnershipType type = pt.getType() == null ? PartnershipType.MARRIED : pt.getType();
            String css = type.name().toLowerCase();

            int x1 = Math.min(xa, xb) + CARD_W;
            int x2 = Math.max(xa, xb);
            int y = rowTop[ra] + CARD_H / 2;
            if (type == PartnershipType.MARRIED) {
                lines.add(new TreeLine("M " + x1 + " " + (y - 3) + " H " + x2, css));
                lines.add(new TreeLine("M " + x1 + " " + (y + 3) + " H " + x2, css));
            } else {
                lines.add(new TreeLine("M " + x1 + " " + y + " H " + x2, css));
            }
        }
    }

    private void addArcLines(List<Arc> arcs, int[] rowTop, List<TreeLine> lines) {
        for (Arc arc : arcs) {
            int arcY = rowTop[arc.row] - ARC_BASE - arc.lane * LANE;
            String d = "M " + arc.x1 + " " + rowTop[arc.leftTop] + " V " + arcY
                    + " H " + arc.x2 + " V " + rowTop[arc.rightTop];
            lines.add(new TreeLine(d, arc.type.name().toLowerCase()));
        }
    }

    private void addFamilyLines(List<Family> families, Map<UUID, Integer> xOf,
                                Map<UUID, Integer> rowOf, int[] rowTop, List<TreeLine> lines) {
        for (Family fam : families) {
            if (fam.straight) {
                int[] a = fam.anchors.get(0);
                int childRow = rowOf.get(fam.children.get(0).getId());
                lines.add(new TreeLine("M " + a[0] + " " + anchorY(a, rowTop)
                        + " V " + rowTop[childRow], "parent"));
                continue;
            }

            int busY = rowTop[fam.row] + CARD_H + BUS_START + fam.lane * LANE;
            StringBuilder d = new StringBuilder();

            for (int[] a : fam.anchors) {
                d.append("M ").append(a[0]).append(' ').append(anchorY(a, rowTop))
                        .append(" V ").append(busY).append(' ');
            }
            for (int i = 0; i < fam.children.size(); i++) {
                int childRow = rowOf.get(fam.children.get(i).getId());
                d.append("M ").append(fam.drops.get(i)).append(' ').append(busY)
                        .append(" V ").append(rowTop[childRow]).append(' ');
            }
            if (fam.min < fam.max) {
                d.append("M ").append(fam.min).append(' ').append(busY).append(" H ").append(fam.max);
            }
            lines.add(new TreeLine(d.toString().trim(), "parent"));
        }
    }

    /** Startpunkt einer Linie: Kartenunterkante oder direkt unter der Partner-Linie. */
    private int anchorY(int[] anchor, int[] rowTop) {
        int top = rowTop[anchor[1]];
        return switch (anchor[2]) {
            case 1 -> top + CARD_H / 2 + 4;
            case 2 -> top + CARD_H / 2 + 1;
            default -> top + CARD_H;
        };
    }

    // ------------------------------------------------------------------

    private static String pairKey(UUID a, UUID b) {
        return a.compareTo(b) < 0 ? a + "|" + b : b + "|" + a;
    }

    private static List<UUID> parentIds(Person p) {
        List<UUID> ids = new ArrayList<>(2);
        if (p.getFather() != null) ids.add(p.getFather().getId());
        if (p.getMother() != null) ids.add(p.getMother().getId());
        return ids;
    }

    private static UUID idOf(Person p) {
        return p == null ? null : p.getId();
    }
}