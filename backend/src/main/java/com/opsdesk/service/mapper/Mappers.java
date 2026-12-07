package com.opsdesk.service.mapper;

import com.opsdesk.domain.*;
import com.opsdesk.dto.*;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;

/**
 * Static factories to convert domain entities into API DTOs.
 * Keeps controllers free of mapping code and avoids leaking JPA
 * state through the response.
 */
public final class Mappers {

    private Mappers() {}

    private static String fmt(OffsetDateTime ts) {
        return ts == null ? null : ts.format(DateTimeFormatter.ISO_OFFSET_DATE_TIME);
    }

    public static UserSummary toSummary(User u) {
        if (u == null) return null;
        String role = u.getRole() != null ? u.getRole().getName() : null;
        return new UserSummary(u.getId(), u.getEmail(), u.getFullName(), role, u.isActive());
    }

    public static UserDetail toDetail(User u) {
        if (u == null) return null;
        String role = u.getRole() != null ? u.getRole().getName() : null;
        return new UserDetail(u.getId(), u.getEmail(), u.getFullName(), role, u.isActive(),
                fmt(u.getCreatedAt()), fmt(u.getUpdatedAt()));
    }

    public static CategorySummary toSummary(TicketCategory c) {
        if (c == null) return null;
        return new CategorySummary(c.getId(), c.getName(), c.getDescription(), c.isActive());
    }

    public static AssetSummary toAssetSummary(Asset a) {
        if (a == null) return null;
        User owner = a.getAssignedUser();
        return new AssetSummary(a.getId(), a.getName(), a.getAssetTag(), a.getAssetType(),
                a.getManufacturer(), a.getModel(), a.getStatus(),
                owner == null ? null : owner.getId(),
                owner == null ? null : owner.getFullName());
    }

    public static AssetDetail toAssetDetail(Asset a) {
        if (a == null) return null;
        User owner = a.getAssignedUser();
        return new AssetDetail(a.getId(), a.getName(), a.getAssetTag(), a.getAssetType(),
                a.getManufacturer(), a.getModel(), a.getStatus(),
                owner == null ? null : owner.getId(),
                owner == null ? null : owner.getFullName(),
                a.getPurchaseDate() == null ? null : a.getPurchaseDate().toString(),
                a.getNotes(),
                fmt(a.getCreatedAt()), fmt(a.getUpdatedAt()));
    }

    public static TicketSummary toTicketSummary(Ticket t) {
        if (t == null) return null;
        return new TicketSummary(
                t.getId(),
                t.getTicketNumber(),
                t.getTitle(),
                t.getStatus()    == null ? null : t.getStatus().getName(),
                t.getPriority()  == null ? null : t.getPriority().getName(),
                t.getCategory()  == null ? null : t.getCategory().getName(),
                t.getRequester() == null ? null : t.getRequester().getId(),
                t.getRequester() == null ? null : t.getRequester().getFullName(),
                t.getAssignedTo()== null ? null : t.getAssignedTo().getId(),
                t.getAssignedTo()== null ? null : t.getAssignedTo().getFullName(),
                t.getAsset()     == null ? null : t.getAsset().getId(),
                fmt(t.getCreatedAt()),
                fmt(t.getUpdatedAt())
        );
    }

    public static TicketDetail toTicketDetail(Ticket t) {
        if (t == null) return null;
        return new TicketDetail(
                t.getId(),
                t.getTicketNumber(),
                t.getTitle(),
                t.getDescription(),
                t.getStatus()    == null ? null : t.getStatus().getName(),
                t.getPriority()  == null ? null : t.getPriority().getName(),
                t.getCategory()  == null ? null : t.getCategory().getName(),
                t.getRequester() == null ? null : t.getRequester().getId(),
                t.getRequester() == null ? null : t.getRequester().getFullName(),
                t.getAssignedTo()== null ? null : t.getAssignedTo().getId(),
                t.getAssignedTo()== null ? null : t.getAssignedTo().getFullName(),
                t.getAsset()     == null ? null : t.getAsset().getId(),
                t.getAsset()     == null ? null : t.getAsset().getAssetTag(),
                t.getAsset()     == null ? null : t.getAsset().getName(),
                t.getResolutionNotes(),
                fmt(t.getCreatedAt()),
                fmt(t.getUpdatedAt()),
                fmt(t.getResolvedAt()),
                fmt(t.getClosedAt())
        );
    }

    public static CommentView toCommentView(TicketComment c) {
        if (c == null) return null;
        return new CommentView(c.getId(),
                c.getAuthor() == null ? null : c.getAuthor().getId(),
                c.getAuthor() == null ? null : c.getAuthor().getFullName(),
                c.getBody(),
                c.isInternalNote(),
                fmt(c.getCreatedAt()));
    }

    public static HistoryEntry toHistoryView(TicketHistory h) {
        if (h == null) return null;
        return new HistoryEntry(h.getId(),
                h.getActor() == null ? null : h.getActor().getId(),
                h.getActor() == null ? null : h.getActor().getFullName(),
                h.getAction(),
                h.getFromValue(),
                h.getToValue(),
                h.getNote(),
                fmt(h.getCreatedAt()));
    }
}
