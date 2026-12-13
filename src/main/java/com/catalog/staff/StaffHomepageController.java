package com.catalog.staff;

import java.util.Map;
import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/api/v1/staff/homepage")
public class StaffHomepageController {

    private final StaffHomepageService homepage;

    public StaffHomepageController(StaffHomepageService homepage) {
        this.homepage = homepage;
    }

    @GetMapping
    public Map<String, Object> get() {
        return homepage.get();
    }

    @PatchMapping
    public Map<String, Object> patch(@RequestBody StaffHomepageDto.PatchRequest request) {
        return homepage.patch(request);
    }

    @PostMapping(path = "/carousel", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @ResponseStatus(HttpStatus.CREATED)
    public Map<String, Object> addCarousel(
            @RequestParam("file") MultipartFile file,
            @RequestParam String href,
            @RequestParam(required = false) String kicker,
            @RequestParam(required = false) String title,
            @RequestParam(required = false) String ctaLabel) {
        return homepage.addCarousel(file, href, kicker, title, ctaLabel);
    }

    @PatchMapping("/carousel/{itemId}")
    public Map<String, Object> patchCarousel(@PathVariable UUID itemId, @RequestBody StaffHomepageDto.PatchCarouselRequest request) {
        return homepage.patchCarousel(itemId, request);
    }

    @DeleteMapping("/carousel/{itemId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void deleteCarousel(@PathVariable UUID itemId) {
        homepage.deleteCarousel(itemId);
    }

    @PutMapping("/carousel/order")
    public Map<String, Object> reorderCarousel(@RequestBody StaffHomepageDto.CarouselOrderRequest request) {
        return homepage.reorderCarousel(request);
    }

    @PutMapping("/selections")
    public Map<String, Object> putSelections(@RequestBody StaffHomepageDto.SelectionsRequest request) {
        return homepage.putSelections(request);
    }
}
