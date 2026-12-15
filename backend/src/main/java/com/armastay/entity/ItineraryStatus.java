package com.armastay.entity;

/** Life of a route booked as one unit (RTE). CONFIRMED, FAILED, COMPENSATED and CANCELLED are final. */
public enum ItineraryStatus {
    DRAFT, HOLDING, PAYING, CONFIRMED, FAILED, COMPENSATED, CANCELLED;

    public boolean isFinal() {
        return this == CONFIRMED || this == FAILED || this == COMPENSATED || this == CANCELLED;
    }
}
