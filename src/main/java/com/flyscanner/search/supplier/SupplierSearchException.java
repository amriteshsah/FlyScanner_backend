package com.flyscanner.search.supplier;

/** A provider failure with a sanitized message safe for public search responses. */
public final class SupplierSearchException extends RuntimeException {
    public SupplierSearchException(String safeMessage) {
        super(safeMessage);
    }
}
