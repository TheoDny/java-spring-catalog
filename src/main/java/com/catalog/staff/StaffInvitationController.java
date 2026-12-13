package com.catalog.staff;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/invitations")
public class StaffInvitationController {

    private final StaffInvitationService invitations;

    public StaffInvitationController(StaffInvitationService invitations) {
        this.invitations = invitations;
    }

    @GetMapping
    public Map<String, Object> list() {
        return invitations.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> create(@RequestBody StaffInvitationDto.CreateRequest request) {
        return invitations.create(request);
    }

    @PostMapping("/{invitationId}/resend")
    public Map<String, Object> resend(@PathVariable UUID invitationId) {
        return invitations.resend(invitationId);
    }
}
