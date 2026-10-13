package at.leschnik.familytree.controller;

import at.leschnik.familytree.dto.PersonForm;
import at.leschnik.familytree.entity.Gender;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import at.leschnik.familytree.service.FamilyTreeService;
import at.leschnik.familytree.service.PersonService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;
import at.leschnik.familytree.dto.RelativeForm;

import java.util.UUID;

@Controller
@RequiredArgsConstructor
@RequestMapping("/trees/{treeId}/persons")
public class PersonController {

    private final PersonService personService;
    private final FamilyTreeService familyTreeService;

    @GetMapping
    public String list(@PathVariable UUID treeId,
                       @RequestParam(required = false) String q,
                       Model model) {
        model.addAttribute("familyTree", familyTreeService.findById(treeId));
        model.addAttribute("persons", personService.findAll(treeId, q));
        model.addAttribute("q", q);
        return "persons";
    }

    @GetMapping("/new")
    public String createForm(@PathVariable UUID treeId,
                             @RequestParam(required = false) UUID parentId,
                             Model model) {
        PersonForm form = new PersonForm();
        if (parentId != null) {
            Person parent = personService.findInTree(treeId, parentId);
            form.setLastName(parent.getLastName());
            if (parent.getGender() == Gender.FEMALE) form.setMotherId(parentId);
            else form.setFatherId(parentId);
        }
        return formView(model, treeId, form, false);
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable UUID treeId, @PathVariable UUID id, Model model) {
        return formView(model, treeId, personService.formFor(treeId, id), true);
    }

    @PostMapping
    public String create(@PathVariable UUID treeId,
                         @Valid @ModelAttribute("person") PersonForm form,
                         BindingResult result, Model model) {
        if (result.hasErrors()) return formView(model, treeId, form, false);
        try {
            Person saved = personService.create(treeId, form);
            return "redirect:/trees/" + treeId + "/persons/" + saved.getId();
        } catch (IllegalArgumentException e) {
            result.reject("invalid", e.getMessage());
            return formView(model, treeId, form, false);
        }
    }

    @PostMapping("/{id}")
    public String update(@PathVariable UUID treeId,
                         @PathVariable UUID id,
                         @Valid @ModelAttribute("person") PersonForm form,
                         BindingResult result, Model model) {
        form.setId(id);
        if (result.hasErrors()) return formView(model, treeId, form, true);
        try {
            personService.update(treeId, id, form);
            return "redirect:/trees/" + treeId + "/persons/" + id;
        } catch (IllegalArgumentException e) {
            result.reject("invalid", e.getMessage());
            return formView(model, treeId, form, true);
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID treeId,
                         @PathVariable UUID id,
                         @RequestParam(required = false) String back) {
        personService.delete(treeId, id);
        return "persons".equals(back)
                ? "redirect:/trees/" + treeId + "/persons"
                : "redirect:/trees/" + treeId;
    }

    @PostMapping("/{id}/partners")
    public String addPartner(@PathVariable UUID treeId,
                             @PathVariable UUID id,
                             @RequestParam UUID partnerId,
                             @RequestParam(required = false) PartnershipType type,
                             RedirectAttributes redirect) {
        try {
            personService.addPartner(id, partnerId, type);
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/trees/" + treeId + "/persons/" + id;
    }

    @PostMapping("/{id}/partners/{partnershipId}/delete")
    public String removePartner(@PathVariable UUID treeId,
                                @PathVariable UUID id,
                                @PathVariable UUID partnershipId) {
        personService.removePartnership(partnershipId);
        return "redirect:/trees/" + treeId + "/persons/" + id;
    }

    private String formView(Model model, UUID treeId, PersonForm form, boolean edit) {
        model.addAttribute("familyTree", familyTreeService.findById(treeId));
        model.addAttribute("person", form);
        model.addAttribute("edit", edit);
        model.addAttribute("genders", Gender.values());
        model.addAttribute("partnershipTypes", PartnershipType.values());
        model.addAttribute("allPersons", personService.findAll(treeId, null));
        return "person-form";
    }
}