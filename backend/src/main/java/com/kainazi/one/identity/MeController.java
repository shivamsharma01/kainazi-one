package com.kainazi.one.identity;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class MeController {

    private final IdentityService identityService;

    public MeController(IdentityService identityService) {
        this.identityService = identityService;
    }

    @GetMapping("/api/me")
    public AuthDtos.CurrentUserResponse me() {
        return identityService.currentUser();
    }
}
