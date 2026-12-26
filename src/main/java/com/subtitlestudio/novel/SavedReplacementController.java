package com.subtitlestudio.novel;

import java.util.List;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RestController;

/** REST API of the saved Find / Replace with pairs (admin). */
@RestController
public class SavedReplacementController {

    private final SavedReplacementService service;

    public SavedReplacementController(SavedReplacementService service) {
        this.service = service;
    }

    @GetMapping("/api/saved-replacements")
    public List<SavedReplacementDto> list() {
        return service.list();
    }

    @PostMapping("/api/saved-replacements")
    public SavedReplacementDto save(@RequestBody SavedReplacementRequest request) {
        return service.save(request.find(), request.replace(), request.matchCase());
    }

    @DeleteMapping("/api/saved-replacements/{id}")
    public ResponseEntity<Void> delete(@PathVariable long id) {
        service.delete(id);
        return ResponseEntity.noContent().build();
    }
}
