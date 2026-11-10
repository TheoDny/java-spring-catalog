package com.catalog.staff;

import java.math.BigDecimal;
import java.util.List;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.catalog.ProductRepository;
import com.catalog.catalog.VatRate;
import com.catalog.catalog.VatRateRepository;
import com.catalog.common.SecurityHelper;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;

@Service
public class StaffVatService {

    private final VatRateRepository vatRates;
    private final ProductRepository products;

    public StaffVatService(VatRateRepository vatRates, ProductRepository products) {
        this.vatRates = vatRates;
        this.products = products;
    }

    @Transactional(readOnly = true)
    public StaffVatDto.VatListResponse list() {
        SecurityHelper.requireEmployeePlus();
        List<StaffVatDto.VatItem> items = vatRates.findAllByOrderByNameAsc().stream()
                .map(this::toItem)
                .toList();
        return new StaffVatDto.VatListResponse(items);
    }

    @Transactional
    public StaffVatDto.VatItem create(StaffVatDto.CreateVatRequest request) {
        SecurityHelper.requireAdmin();
        validateName(request.name());
        validatePercentage(request.percentage());
        if (vatRates.findByNameIgnoreCase(request.name()).isPresent()) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Name already used.");
        }
        VatRate rate = new VatRate();
        rate.setName(request.name().trim());
        rate.setPercentage(request.percentage());
        rate.setActive(true);
        return toItem(vatRates.save(rate));
    }

    @Transactional
    public StaffVatDto.VatItem patch(java.util.UUID id, StaffVatDto.PatchVatRequest request) {
        SecurityHelper.requireAdmin();
        VatRate rate = vatRates.findById(id).orElseThrow(Errors::notFound);
        if (request.version() != rate.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        validateName(request.name());
        if (vatRates.findByNameIgnoreCase(request.name()).filter(r -> !r.getId().equals(id)).isPresent()) {
            throw Errors.conflict(ErrorCode.EMAIL_TAKEN, "Name already used.");
        }
        rate.setName(request.name().trim());
        return toItem(rate);
    }

    @Transactional
    public StaffVatDto.VatItem activate(java.util.UUID id) {
        SecurityHelper.requireAdmin();
        VatRate rate = vatRates.findById(id).orElseThrow(Errors::notFound);
        rate.setActive(true);
        return toItem(rate);
    }

    @Transactional
    public StaffVatDto.VatItem deactivate(java.util.UUID id) {
        SecurityHelper.requireAdmin();
        VatRate rate = vatRates.findById(id).orElseThrow(Errors::notFound);
        rate.setActive(false);
        return toItem(rate);
    }

    @Transactional
    public void delete(java.util.UUID id) {
        SecurityHelper.requireAdmin();
        if (products.countByVatRateId(id) > 0) {
            throw Errors.conflict(ErrorCode.VAT_IN_USE, "VAT rate is in use.");
        }
        VatRate rate = vatRates.findById(id).orElseThrow(Errors::notFound);
        vatRates.delete(rate);
    }

    private StaffVatDto.VatItem toItem(VatRate rate) {
        boolean inUse = products.countByVatRateId(rate.getId()) > 0;
        return new StaffVatDto.VatItem(
                rate.getId(), rate.getName(), rate.getPercentage(), rate.isActive(), inUse, rate.getVersion());
    }

    private static void validateName(String name) {
        if (name == null || name.isBlank() || name.length() > 40) {
            throw Errors.validation("Invalid VAT name.");
        }
    }

    private static void validatePercentage(BigDecimal percentage) {
        if (percentage == null || percentage.compareTo(BigDecimal.ZERO) < 0 || percentage.compareTo(new BigDecimal("100")) > 0) {
            throw Errors.validation("Invalid percentage.");
        }
    }
}
