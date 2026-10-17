package at.leschnik.familytree.controller;

import at.leschnik.familytree.dto.TreeLayout;
import at.leschnik.familytree.entity.FamilyTree;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.service.FamilyTreeService;
import at.leschnik.familytree.service.PanelService;
import at.leschnik.familytree.service.TreeLayoutService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.UUID;

@Controller
@RequiredArgsConstructor
public class FamilyTreeController {

    private final FamilyTreeService familyTreeService;
    private final TreeLayoutService treeLayoutService;
    private final PanelService panelService;

    @GetMapping("/trees")
    public String list(Model model) {
        model.addAttribute("summaries", familyTreeService.summaries());
        return "trees";
    }

    @PostMapping("/trees")
    public String create(@RequestParam String name, RedirectAttributes redirect) {
        try {
            FamilyTree tree = familyTreeService.create(name);
            return "redirect:/trees/" + tree.getId();
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
            return "redirect:/trees";
        }
    }

    @PostMapping("/trees/{id}/delete")
    public String delete(@PathVariable UUID id) {
        familyTreeService.delete(id);
        return "redirect:/trees";
    }

    /** selected = Person, deren Details links angezeigt werden (optional). */
    @GetMapping("/trees/{treeId}")
    public String view(@PathVariable UUID treeId,
                       @RequestParam(required = false) UUID selected,
                       Model model) {
        TreeLayout layout = treeLayoutService.layout(treeId);

        model.addAttribute("familyTree", familyTreeService.findById(treeId));
        model.addAttribute("layout", layout);
        model.addAttribute("noPersons", layout.getNodes().isEmpty());
        model.addAttribute("partnershipTypes", PartnershipType.values());

        if (selected != null) {
            model.addAttribute("panel", panelService.panel(treeId, selected));
            model.addAttribute("selectedId", selected);
        }
        return "tree";
    }
}