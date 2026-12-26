package com.railsync.assistant;

import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/assistant")
public class AssistantController {
    private final AssistantService service;

    public AssistantController(AssistantService service) { this.service = service; }

    @PostMapping("/recommendations")
    AssistantReply recommendations(@Valid @RequestBody AssistantRequest request) {
        return service.respond(request.message());
    }
}
