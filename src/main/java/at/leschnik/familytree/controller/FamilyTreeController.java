package at.leschnik.familytree.controller;

import at.leschnik.familytree.entity.FamilyTree;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import at.leschnik.familytree.service.FamilyTreeService;
import at.leschnik.familytree.service.PersonService;
import at.leschnik.familytree.service.TreeService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Controller
@RequiredArgsConstructor
public class FamilyTreeController {

    private final FamilyTreeService familyTreeService;
    private final PersonService personService;
    private final TreeService treeService;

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

    @GetMapping({"/trees/{treeId}", "/trees/{treeId}/persons/{personId}"})
    public String view(@PathVariable UUID treeId,
                       @PathVariable(required = false) UUID personId,
                       Model model) {
        FamilyTree familyTree = familyTreeService.findById(treeId);
        List<Person> allPersons = personService.findAll(treeId, null);

        model.addAttribute("familyTree", familyTree);
        model.addAttribute("allPersons", allPersons);

        Optional<Person> focus = personId != null
                ? Optional.of(personService.findInTree(treeId, personId))
                : treeService.defaultFocus(treeId);

        if (focus.isEmpty()) {
            model.addAttribute("noPersons", true);
            return "tree";
        }

        Person person = focus.get();
        model.addAttribute("noPersons", false);
        model.addAttribute("focusId", person.getId());
        model.addAttribute("details", treeService.getDetails(person));
        model.addAttribute("treeRoot", treeService.buildTree(treeService.findRoot(person)));
        model.addAttribute("partnershipTypes", PartnershipType.values());
        return "tree";
    }
}