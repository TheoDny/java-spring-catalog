package com.catalog.staff;

import java.util.List;
import java.util.UUID;

public final class StaffRestockDto {

    private StaffRestockDto() {
    }

    public record CreateRequest(UUID supplierId) {
    }

    public record PatchRequest(int version, List<LineInput> lines) {
    }

    public record LineInput(UUID productId, int orderedQuantity, String comment) {
    }

    public record DecisionRequest(int version, List<AcceptedLine> accepted) {
    }

    public record AcceptedLine(UUID productId, int acceptedQuantity) {
    }
}
