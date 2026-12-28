package com.localys.marketplace.config;

import com.localys.marketplace.service.RateLimitService;
import jakarta.servlet.Filter;

/** Lets tests in other packages build the filter. */
public final class RateLimitFilterAccess {

    private RateLimitFilterAccess() {
    }

    public static Filter create(RateLimitService limiter) {
        return new RateLimitFilter(limiter);
    }
}
