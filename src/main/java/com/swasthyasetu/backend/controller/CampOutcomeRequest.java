package com.swasthyasetu.backend.controller;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CampOutcomeRequest(
        @NotNull @Min(0) Integer attendees,
        @Min(0) Integer referrals,
        @Size(max = 500) String servicesDelivered,
        @Size(max = 1000) String notes
) {}
