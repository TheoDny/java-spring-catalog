package com.catalog.common;

import java.util.UUID;

import com.github.f4b6a3.uuid.UuidCreator;

public final class Ids {

    private Ids() {
    }

    public static UUID v7() {
        return UuidCreator.getTimeOrderedEpoch();
    }
}
