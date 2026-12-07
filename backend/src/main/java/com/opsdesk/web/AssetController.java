package com.opsdesk.web;

import com.opsdesk.dto.*;
import com.opsdesk.service.AssetService;
import com.opsdesk.service.mapper.Mappers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/assets")
@SecurityRequirement(name = "cookieAuth")
@Tag(name = "Assets", description = "IT asset management")
public class AssetController {

    private final AssetService assetService;

    public AssetController(AssetService assetService) {
        this.assetService = assetService;
    }

    @GetMapping
    @PreAuthorize("hasAnyRole('TECHNICIAN','ADMIN')")
    @Operation(summary = "Search assets.")
    public PageResponse<AssetSummary> search(
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String type,
            @RequestParam(required = false) String status,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        Page<com.opsdesk.domain.Asset> result = assetService.search(q, type, status,
                PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name")));
        return PageResponse.of(
                result.getContent().stream().map(Mappers::toAssetSummary).toList(),
                page, size, result.getTotalElements());
    }

    @GetMapping("/{id}")
    @PreAuthorize("hasAnyRole('TECHNICIAN','ADMIN')")
    @Operation(summary = "Get asset details.")
    public AssetDetail get(@PathVariable Long id) {
        return Mappers.toAssetDetail(assetService.getById(id));
    }

    @GetMapping("/by-user/{userId}")
    @PreAuthorize("hasAnyRole('TECHNICIAN','ADMIN') or #userId == authentication.principal.id")
    @Operation(summary = "List assets assigned to a specific user.")
    public List<AssetSummary> byUser(@PathVariable Long userId) {
        return assetService.listForUser(userId).stream().map(Mappers::toAssetSummary).toList();
    }

    @PostMapping
    @PreAuthorize("hasAnyRole('TECHNICIAN','ADMIN')")
    @Operation(summary = "Create an asset.")
    public ResponseEntity<AssetDetail> create(@Valid @RequestBody CreateAssetRequest req) {
        var a = assetService.create(req);
        return ResponseEntity.status(201).body(Mappers.toAssetDetail(a));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasAnyRole('TECHNICIAN','ADMIN')")
    @Operation(summary = "Update an asset.")
    public AssetDetail update(@PathVariable Long id, @Valid @RequestBody UpdateAssetRequest req) {
        return Mappers.toAssetDetail(assetService.update(id, req));
    }

    @DeleteMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Delete an asset (admin only).")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        assetService.delete(id);
        return ResponseEntity.noContent().build();
    }
}
