package pt.adrianojlt.modb.titles.controller;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import jakarta.validation.constraints.Positive;
import pt.adrianojlt.modb.auth.security.AuthenticatedUser;
import pt.adrianojlt.modb.titles.dto.PersonResponse;
import pt.adrianojlt.modb.titles.service.TitleService;

@RestController
@RequestMapping("/api/people")
public class PersonController {

    private final TitleService titleService;

    public PersonController(TitleService titleService) {
        this.titleService = titleService;
    }

    @GetMapping("/{tmdbId}")
    public ResponseEntity<PersonResponse> getPerson(
            @AuthenticationPrincipal AuthenticatedUser principal,
            @PathVariable
            @Positive(message = "tmdbId must be a positive number")
            long tmdbId) {
        return ResponseEntity.ok(titleService.getPerson(principal.getUserId(), tmdbId));
    }
}
