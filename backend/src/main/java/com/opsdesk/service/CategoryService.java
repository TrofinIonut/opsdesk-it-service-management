package com.opsdesk.service;

import com.opsdesk.domain.TicketCategory;
import com.opsdesk.dto.CreateCategoryRequest;
import com.opsdesk.dto.UpdateCategoryRequest;
import com.opsdesk.repository.TicketCategoryRepository;
import com.opsdesk.service.exception.AppException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
public class CategoryService {

    private final TicketCategoryRepository categoryRepository;

    public CategoryService(TicketCategoryRepository categoryRepository) {
        this.categoryRepository = categoryRepository;
    }

    @Transactional(readOnly = true)
    public List<TicketCategory> listAll() {
        return categoryRepository.findAll();
    }

    @Transactional(readOnly = true)
    public List<TicketCategory> listActive() {
        return categoryRepository.findAllByActiveTrueOrderByName();
    }

    @Transactional(readOnly = true)
    public TicketCategory getById(Long id) {
        return categoryRepository.findById(id).orElseThrow(() -> AppException.notFound("Category"));
    }

    @Transactional
    public TicketCategory create(CreateCategoryRequest req) {
        categoryRepository.findByNameIgnoreCase(req.name()).ifPresent(c -> {
            throw AppException.conflict("Category name already exists: " + req.name());
        });
        TicketCategory c = new TicketCategory();
        c.setName(req.name());
        c.setDescription(req.description() == null ? "" : req.description());
        c.setActive(req.active() == null || req.active());
        return categoryRepository.save(c);
    }

    @Transactional
    public TicketCategory update(Long id, UpdateCategoryRequest req) {
        TicketCategory c = getById(id);
        categoryRepository.findByNameIgnoreCase(req.name()).ifPresent(other -> {
            if (!other.getId().equals(c.getId())) {
                throw AppException.conflict("Category name already exists: " + req.name());
            }
        });
        c.setName(req.name());
        c.setDescription(req.description() == null ? "" : req.description());
        if (req.active() != null) c.setActive(req.active());
        return c;
    }
}
