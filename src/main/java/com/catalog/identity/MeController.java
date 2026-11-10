package com.catalog.identity;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/me")
public class MeController {

    private final MeService meService;

    public MeController(MeService meService) {
        this.meService = meService;
    }

    @GetMapping
    public MeDto.MeResponse me() {
        return meService.me();
    }

    @PatchMapping
    public MeDto.MeResponse patch(@RequestBody MeDto.PatchMeRequest request) {
        return meService.patch(request);
    }

    @PatchMapping("/email")
    public MeDto.MeResponse patchEmail(@RequestBody MeDto.PatchEmailRequest request) {
        return meService.patchEmail(request);
    }

    @PatchMapping("/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void patchPassword(@RequestBody MeDto.PatchPasswordRequest request) {
        meService.patchPassword(request);
    }

    @PutMapping("/photo")
    public MeDto.PhotoResponse putPhoto(@RequestPart("file") MultipartFile file) {
        return meService.putPhoto(file);
    }

    @DeleteMapping("/photo")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deletePhoto() {
        meService.deletePhoto();
    }

    @GetMapping("/sessions")
    public MeDto.SessionsResponse sessions() {
        return meService.sessions();
    }

    @DeleteMapping("/sessions/{sessionId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void revokeSession(@PathVariable UUID sessionId) {
        meService.revokeSession(sessionId);
    }
}
