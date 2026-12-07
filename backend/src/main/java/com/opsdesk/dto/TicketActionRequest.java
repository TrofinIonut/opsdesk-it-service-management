package com.opsdesk.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/**
 * Generic action payload for status/priority/assignment endpoints.
 */
public record TicketActionRequest(
        @NotBlank @Size(max = 40) String action,
        String value,        // free-form, interpreted by the service per action
        @Size(max = 255) String note
) {}
