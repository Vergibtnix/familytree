package at.leschnik.familytree.controller;

import at.leschnik.familytree.dto.PersonForm;
import at.leschnik.familytree.dto.RelativeForm;
import at.leschnik.familytree.entity.Gender;
import at.leschnik.familytree.entity.PartnershipType;
import at.leschnik.familytree.entity.Person;
import at.leschnik.familytree.exception.DuplicatePersonException;
import at.leschnik.familytree.service.FamilyTreeService;
import at.leschnik.familytree.service.PanelService;
import at.leschnik.familytree.service.PersonService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.UUID;

@Controller
@RequiredArgsConstructor
@RequestMapping("/trees/{treeId}/persons")
public class PersonController {

    private final PersonService personService;
    private final PanelService panelService;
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
    public String createForm(@PathVariable UUID treeId, Model model) {
        return formView(model, treeId, new PersonForm(), false);
    }

    @GetMapping("/{id}")
    public String open(@PathVariable UUID treeId, @PathVariable UUID id) {
        return "redirect:/trees/" + treeId + "/persons/" + id + "/edit";
    }

    @GetMapping("/{id}/edit")
    public String editForm(@PathVariable UUID treeId, @PathVariable UUID id, Model model) {
        return formView(model, treeId, personService.formFor(treeId, id), true);
    }

    /** HTML-Baustein für die linke Leiste (wird per JavaScript nachgeladen). */
    @GetMapping("/{id}/panel")
    public String panel(@PathVariable UUID treeId, @PathVariable UUID id, Model model) {
        model.addAttribute("familyTree", familyTreeService.findById(treeId));
        model.addAttribute("d", panelService.panel(treeId, id));
        return "fragments/person-panel :: panel";
    }

    @PostMapping
    public String create(@PathVariable UUID treeId,
                         @Valid @ModelAttribute("person") PersonForm form,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirect) {
        if (result.hasErrors()) return formView(model, treeId, form, false);
        try {
            Person saved = personService.create(treeId, form);
            redirect.addFlashAttribute("success", saved.getFullName() + " wurde hinzugefügt.");
            return "redirect:/trees/" + treeId + "?selected=" + saved.getId();
        } catch (DuplicatePersonException e) {
            result.reject("duplicate", e.getMessage());
            model.addAttribute("duplicateOf", e.getExisting());
            return formView(model, treeId, form, false);
        } catch (IllegalArgumentException e) {
            result.reject("invalid", e.getMessage());
            return formView(model, treeId, form, false);
        }
    }

    @PostMapping("/{id}")
    public String update(@PathVariable UUID treeId,
                         @PathVariable UUID id,
                         @Valid @ModelAttribute("person") PersonForm form,
                         BindingResult result,
                         Model model,
                         RedirectAttributes redirect) {
        form.setId(id);
        if (result.hasErrors()) return formView(model, treeId, form, true);
        try {
            Person saved = personService.update(treeId, id, form);
            redirect.addFlashAttribute("success", "Änderungen an " + saved.getFullName() + " gespeichert.");
            return "redirect:/trees/" + treeId + "?selected=" + id;
        } catch (IllegalArgumentException e) {
            result.reject("invalid", e.getMessage());
            return formView(model, treeId, form, true);
        }
    }

    @PostMapping("/{id}/delete")
    public String delete(@PathVariable UUID treeId,
                         @PathVariable UUID id,
                         @RequestParam(required = false) String back,
                         RedirectAttributes redirect) {
        personService.delete(treeId, id);
        redirect.addFlashAttribute("success", "Person wurde gelöscht.");
        return "persons".equals(back)
                ? "redirect:/trees/" + treeId + "/persons"
                : "redirect:/trees/" + treeId;
    }

    /**
     * Wird vom "+"-Menü und von der linken Leiste aufgerufen.
     * Mit existingId wird eine vorhandene Person verbunden, sonst eine neue angelegt.
     */
    @PostMapping("/{id}/relatives")
    public String addRelative(@PathVariable UUID treeId,
                              @PathVariable UUID id,
                              @Valid @ModelAttribute("relativeForm") RelativeForm form,
                              BindingResult result,
                              RedirectAttributes redirect) {
        if (result.hasErrors()) {
            redirect.addFlashAttribute("error", "Bitte eine Beziehung auswählen");
            return "redirect:/trees/" + treeId + "?selected=" + id;
        }
        try {
            if (form.getExistingId() != null) {
                Person other = personService.linkRelative(
                        treeId, id, form.getRelation(), form.getExistingId(), form.getPartnershipType());
                redirect.addFlashAttribute("success", other.getFullName() + " wurde verbunden.");
            } else if (form.getFirstName() == null || form.getFirstName().isBlank()) {
                redirect.addFlashAttribute("error", "Bitte einen Vornamen eingeben");
            } else {
                Person added = personService.addRelative(treeId, id, form);
                redirect.addFlashAttribute("success", added.getFullName() + " wurde hinzugefügt.");
            }
        } catch (IllegalArgumentException e) {
            redirect.addFlashAttribute("error", e.getMessage());
        }
        return "redirect:/trees/" + treeId + "?selected=" + id;
    }

    @PostMapping("/{id}/partners/{partnershipId}/delete")
    public String removePartner(@PathVariable UUID treeId,
                                @PathVariable UUID id,
                                @PathVariable UUID partnershipId,
                                @RequestParam(required = false) String back,
                                RedirectAttributes redirect) {
        personService.removePartnership(partnershipId);
        redirect.addFlashAttribute("success", "Partnerschaft wurde getrennt.");
        return "tree".equals(back)
                ? "redirect:/trees/" + treeId + "?selected=" + id
                : "redirect:/trees/" + treeId + "/persons/" + id + "/edit";
    }

    private String formView(Model model, UUID treeId, PersonForm form, boolean edit) {
        boolean saved = edit && form.getId() != null;
        model.addAttribute("familyTree", familyTreeService.findById(treeId));
        model.addAttribute("person", form);
        model.addAttribute("edit", edit);
        model.addAttribute("genders", Gender.values());
        model.addAttribute("partnershipTypes", PartnershipType.values());
        model.addAttribute("allPersons", personService.findAll(treeId, null));
        model.addAttribute("partnerships", saved ? personService.partnershipsOf(form.getId()) : List.of());
        model.addAttribute("stepParents", saved ? panelService.stepParents(treeId, form.getId()) : List.of());
        return "person-form";
    }
}