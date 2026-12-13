package com.catalog.account;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.catalog.audit.ApplicationLogAction;
import com.catalog.audit.ApplicationLogResources;
import com.catalog.audit.ApplicationLogService;
import com.catalog.common.SecurityHelper;
import com.catalog.common.error.ErrorCode;
import com.catalog.common.error.Errors;
import com.catalog.identity.Account;
import com.catalog.identity.AccountRepository;
import com.catalog.order.SaleOrder;
import com.catalog.order.SaleOrderRepository;
import com.catalog.order.SaleOrderStatus;

@Service
public class AccountService {

    private final AddressRepository addresses;
    private final AccountRepository accounts;
    private final SaleOrderRepository orders;
    private final ApplicationLogService applicationLogs;

    public AccountService(
            AddressRepository addresses,
            AccountRepository accounts,
            SaleOrderRepository orders,
            ApplicationLogService applicationLogs) {
        this.addresses = addresses;
        this.accounts = accounts;
        this.orders = orders;
        this.applicationLogs = applicationLogs;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> overview() {
        SecurityHelper.requireCustomer();
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        Account account = accounts.findById(accountId).orElseThrow(Errors::notFound);
        Map<String, Object> map = new HashMap<>();
        map.put("firstName", account.getFirstName());
        map.put("currentOrder", findCurrentOrder(accountId));
        map.put("defaultAddress", addresses.findByAccountIdAndDefaultAddressTrue(accountId).map(this::addressJson).orElse(null));
        map.put(
                "recentOrder",
                orders.findFirstByCustomer_IdAndStatusInOrderByCreatedAtDesc(
                                accountId, List.of(SaleOrderStatus.DELIVERED, SaleOrderStatus.CANCELLED))
                        .map(this::orderSummary)
                        .orElse(null));
        return map;
    }

    @Transactional(readOnly = true)
    public Map<String, Object> listAddresses() {
        SecurityHelper.requireCustomer();
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        List<Map<String, Object>> items = addresses.findByAccountIdOrderByDefaultAddressDescCreatedAtAsc(accountId).stream()
                .map(this::addressJson)
                .toList();
        return Map.of("items", items);
    }

    @Transactional
    public Map<String, Object> createAddress(AddressDto.AddressRequest request) {
        SecurityHelper.requireCustomer();
        Account account = accounts.findById(SecurityHelper.requirePrincipal().accountId()).orElseThrow(Errors::notFound);
        validateAddress(request);
        boolean first = addresses.countByAccountId(account.getId()) == 0;
        Address address = new Address();
        address.setAccount(account);
        apply(address, request);
        address.setDefaultAddress(first || request.defaultAddress());
        if (address.isDefaultAddress()) {
            clearDefault(account.getId());
            addresses.flush();
        }
        Address saved = addresses.save(address);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ADDRESS_CREATED,
                ApplicationLogResources.ADDRESS,
                saved.getId(),
                "Created address.");
        return addressJson(saved);
    }

    @Transactional
    public Map<String, Object> patchAddress(UUID addressId, AddressDto.PatchAddressRequest request) {
        SecurityHelper.requireCustomer();
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        Address address = addresses.findById(addressId).filter(a -> a.getAccount().getId().equals(accountId)).orElseThrow(Errors::notFound);
        if (request.version() != address.getVersion()) {
            throw Errors.conflict(ErrorCode.VERSION_CONFLICT, "Stale version.");
        }
        validatePatch(request);
        applyPatch(address, request);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ADDRESS_UPDATED,
                ApplicationLogResources.ADDRESS,
                address.getId(),
                "Updated address.");
        return addressJson(address);
    }

    @Transactional
    public void deleteAddress(UUID addressId) {
        SecurityHelper.requireCustomer();
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        Address address = addresses.findById(addressId).filter(a -> a.getAccount().getId().equals(accountId)).orElseThrow(Errors::notFound);
        if (address.isDefaultAddress()) {
            throw Errors.conflict(ErrorCode.DEFAULT_ADDRESS, "Change default first.");
        }
        if (addresses.countByAccountId(accountId) <= 1) {
            throw Errors.conflict(ErrorCode.LAST_ADDRESS, "Cannot delete last address.");
        }
        addresses.delete(address);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ADDRESS_DELETED,
                ApplicationLogResources.ADDRESS,
                addressId,
                "Deleted address.");
    }

    @Transactional
    public Map<String, Object> setDefault(UUID addressId) {
        SecurityHelper.requireCustomer();
        UUID accountId = SecurityHelper.requirePrincipal().accountId();
        Address address = addresses.findById(addressId).filter(a -> a.getAccount().getId().equals(accountId)).orElseThrow(Errors::notFound);
        clearDefault(accountId);
        addresses.flush();
        address.setDefaultAddress(true);
        applicationLogs.recordCurrentActorAudit(
                ApplicationLogAction.ADDRESS_SET_DEFAULT,
                ApplicationLogResources.ADDRESS,
                address.getId(),
                "Set default address.");
        return addressJson(address);
    }

    private Map<String, Object> findCurrentOrder(UUID accountId) {
        return orders.findCustomerPreorders(accountId).stream().findFirst()
                .map(this::orderSummary)
                .orElseGet(() -> orders.findAll(
                                (root, query, cb) -> cb.and(
                                        cb.equal(root.get("customer").get("id"), accountId),
                                        root.get("status").in(
                                                SaleOrderStatus.PLACED,
                                                SaleOrderStatus.PREPARING,
                                                SaleOrderStatus.SHIPPED)),
                                org.springframework.data.domain.PageRequest.of(
                                        0, 1, org.springframework.data.domain.Sort.by("createdAt").descending()))
                        .stream()
                        .findFirst()
                        .map(this::orderSummary)
                        .orElse(null));
    }

    private Map<String, Object> orderSummary(SaleOrder order) {
        return Map.of(
                "id", order.getId(),
                "reference", order.getReference(),
                "status", order.getStatus().name(),
                "totalTtc", order.getTotalTtc());
    }

    private Map<String, Object> addressJson(Address address) {
        Map<String, Object> map = new HashMap<>();
        map.put("id", address.getId());
        map.put("fullName", address.getFullName());
        map.put("line1", address.getLine1());
        map.put("line2", address.getLine2());
        map.put("city", address.getCity());
        map.put("postalCode", address.getPostalCode());
        map.put("country", address.getCountry());
        map.put("default", address.isDefaultAddress());
        map.put("version", address.getVersion());
        return map;
    }

    private void clearDefault(UUID accountId) {
        addresses.findByAccountIdOrderByDefaultAddressDescCreatedAtAsc(accountId).forEach(a -> a.setDefaultAddress(false));
    }

    private static void apply(Address address, AddressDto.AddressRequest request) {
        address.setFullName(request.fullName().trim());
        address.setLine1(request.line1().trim());
        address.setLine2(request.line2());
        address.setCity(request.city().trim());
        address.setPostalCode(request.postalCode().trim());
        address.setCountry(request.country() == null ? "FR" : request.country());
    }

    private static void applyPatch(Address address, AddressDto.PatchAddressRequest request) {
        address.setFullName(request.fullName().trim());
        address.setLine1(request.line1().trim());
        address.setLine2(request.line2());
        address.setCity(request.city().trim());
        address.setPostalCode(request.postalCode().trim());
        address.setCountry(request.country() == null ? "FR" : request.country());
    }

    private static void validateAddress(AddressDto.AddressRequest request) {
        if (!request.postalCode().matches("^[0-9]{5}$")) {
            throw Errors.validation("Invalid postal code.");
        }
        if (request.country() != null && !"FR".equals(request.country())) {
            throw Errors.validation("Country must be FR.");
        }
    }

    private static void validatePatch(AddressDto.PatchAddressRequest request) {
        if (!request.postalCode().matches("^[0-9]{5}$")) {
            throw Errors.validation("Invalid postal code.");
        }
    }
}
