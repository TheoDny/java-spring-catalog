package com.catalog.staff;

import java.util.UUID;

import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/staff/vat-rates")
public class StaffVatController {

    private final StaffVatService vatService;

    public StaffVatController(StaffVatService vatService) {
        this.vatService = vatService;
    }

    @GetMapping
    public StaffVatDto.VatListResponse list() {
        return vatService.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public StaffVatDto.VatItem create(@RequestBody StaffVatDto.CreateVatRequest request) {
        return vatService.create(request);
    }

    @PatchMapping("/{vatRateId}")
    public StaffVatDto.VatItem patch(@PathVariable UUID vatRateId, @RequestBody StaffVatDto.PatchVatRequest request) {
        return vatService.patch(vatRateId, request);
    }

    @PostMapping("/{vatRateId}/activate")
    public StaffVatDto.VatItem activate(@PathVariable UUID vatRateId) {
        return vatService.activate(vatRateId);
    }

    @PostMapping("/{vatRateId}/deactivate")
    public StaffVatDto.VatItem deactivate(@PathVariable UUID vatRateId) {
        return vatService.deactivate(vatRateId);
    }

    @DeleteMapping("/{vatRateId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@PathVariable UUID vatRateId) {
        vatService.delete(vatRateId);
    }
}
