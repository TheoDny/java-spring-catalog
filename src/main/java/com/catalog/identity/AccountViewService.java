package com.catalog.identity;

import org.springframework.stereotype.Service;

import com.catalog.storage.ImageStorageService;

@Service
public class AccountViewService {

    private final ImageStorageService images;

    public AccountViewService(ImageStorageService images) {
        this.images = images;
    }

    public MeDto.MeResponse toMe(Account account) {
        String photoUrl = null;
        if (account.getPhoto() != null && account.getRole().isStaff()) {
            photoUrl = images.publicUrl(account.getPhoto());
        }
        return new MeDto.MeResponse(
                account.getId(),
                account.getEmail(),
                account.getFirstName(),
                account.getLastName(),
                account.getRole(),
                photoUrl,
                account.getCreatedAt(),
                account.getVersion());
    }
}
