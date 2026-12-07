package com.opsdesk.service;

import com.opsdesk.domain.TicketCategory;
import com.opsdesk.dto.CreateCategoryRequest;
import com.opsdesk.dto.UpdateCategoryRequest;
import com.opsdesk.repository.TicketCategoryRepository;
import com.opsdesk.service.exception.AppException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CategoryServiceTest {

    @Mock TicketCategoryRepository categoryRepository;
    @InjectMocks CategoryService categoryService;

    @Test
    void createDefaultsDescriptionAndActiveFlag() {
        when(categoryRepository.findByNameIgnoreCase("Networking")).thenReturn(Optional.empty());
        when(categoryRepository.save(any(TicketCategory.class))).thenAnswer(call -> call.getArgument(0));

        TicketCategory created = categoryService.create(new CreateCategoryRequest("Networking", null, null));

        assertThat(created.getDescription()).isEmpty();
        assertThat(created.isActive()).isTrue();
        verify(categoryRepository).save(created);
    }

    @Test
    void createRejectsCaseInsensitiveDuplicateName() {
        when(categoryRepository.findByNameIgnoreCase("Email")).thenReturn(Optional.of(new TicketCategory()));

        assertThatThrownBy(() -> categoryService.create(new CreateCategoryRequest("Email", "", true)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Category name already exists");
    }

    @Test
    void updatePreservesActiveFlagWhenOmittedAndUpdatesDescription() {
        TicketCategory current = new TicketCategory();
        current.setId(7L);
        current.setName("Email");
        current.setDescription("Old description");
        current.setActive(false);
        when(categoryRepository.findById(7L)).thenReturn(Optional.of(current));
        when(categoryRepository.findByNameIgnoreCase("Email")).thenReturn(Optional.of(current));

        TicketCategory updated = categoryService.update(7L,
                new UpdateCategoryRequest("Email", "Updated description", null));

        assertThat(updated.getDescription()).isEqualTo("Updated description");
        assertThat(updated.isActive()).isFalse();
    }

    @Test
    void updateRejectsRenamingToAnotherCategoryName() {
        TicketCategory current = new TicketCategory(); current.setId(7L);
        TicketCategory other = new TicketCategory(); other.setId(8L);
        when(categoryRepository.findById(7L)).thenReturn(Optional.of(current));
        when(categoryRepository.findByNameIgnoreCase("Support")).thenReturn(Optional.of(other));

        assertThatThrownBy(() -> categoryService.update(7L,
                new UpdateCategoryRequest("Support", "", true)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Category name already exists");
    }
}
