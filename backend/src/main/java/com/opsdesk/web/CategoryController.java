package com.opsdesk.web;

import com.opsdesk.dto.CategorySummary;
import com.opsdesk.dto.CreateCategoryRequest;
import com.opsdesk.dto.UpdateCategoryRequest;
import com.opsdesk.service.CategoryService;
import com.opsdesk.service.mapper.Mappers;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api/categories")
@SecurityRequirement(name = "cookieAuth")
@Tag(name = "Categories", description = "Ticket categories")
public class CategoryController {

    private final CategoryService categoryService;

    public CategoryController(CategoryService categoryService) {
        this.categoryService = categoryService;
    }

    @GetMapping
    @Operation(summary = "List active categories (any authenticated user).")
    public List<CategorySummary> listActive() {
        return categoryService.listActive().stream().map(Mappers::toSummary).toList();
    }

    @GetMapping("/all")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "List all categories including inactive (admin only).")
    public List<CategorySummary> listAll() {
        return categoryService.listAll().stream().map(Mappers::toSummary).toList();
    }

    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Create a category.")
    public ResponseEntity<CategorySummary> create(@Valid @RequestBody CreateCategoryRequest req) {
        var c = categoryService.create(req);
        return ResponseEntity.status(201).body(Mappers.toSummary(c));
    }

    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "Update a category.")
    public CategorySummary update(@PathVariable Long id, @Valid @RequestBody UpdateCategoryRequest req) {
        return Mappers.toSummary(categoryService.update(id, req));
    }
}
