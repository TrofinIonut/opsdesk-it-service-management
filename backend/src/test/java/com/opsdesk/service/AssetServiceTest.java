package com.opsdesk.service;

import com.opsdesk.domain.Asset;
import com.opsdesk.domain.User;
import com.opsdesk.dto.CreateAssetRequest;
import com.opsdesk.dto.UpdateAssetRequest;
import com.opsdesk.repository.AssetRepository;
import com.opsdesk.repository.TicketRepository;
import com.opsdesk.repository.UserRepository;
import com.opsdesk.service.exception.AppException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AssetServiceTest {

    @Mock AssetRepository assetRepository;
    @Mock UserRepository userRepository;
    @Mock TicketRepository ticketRepository;
    @InjectMocks AssetService assetService;

    @Test
    void createNormalizesFieldsAndResolvesAssignedUser() {
        User assignee = new User();
        assignee.setId(9L);
        when(assetRepository.findByAssetTag("TAG-9")).thenReturn(Optional.empty());
        when(userRepository.findById(9L)).thenReturn(Optional.of(assignee));
        when(assetRepository.save(any(Asset.class))).thenAnswer(call -> call.getArgument(0));

        Asset created = assetService.create(new CreateAssetRequest(
                "  Work laptop  ", " TAG-9 ", " LAPTOP ", "Maker", "Model", "IN_USE", 9L,
                "2025-03-04", "Assigned kit"));

        assertThat(created.getName()).isEqualTo("Work laptop");
        assertThat(created.getAssetTag()).isEqualTo("TAG-9");
        assertThat(created.getAssetType()).isEqualTo("LAPTOP");
        assertThat(created.getAssignedUser()).isSameAs(assignee);
        assertThat(created.getPurchaseDate()).isEqualTo(LocalDate.of(2025, 3, 4));
        verify(assetRepository).save(created);
    }

    @Test
    void createRejectsDuplicateAssetTagBeforeResolvingReferences() {
        when(assetRepository.findByAssetTag("TAG-9")).thenReturn(Optional.of(new Asset()));

        assertThatThrownBy(() -> assetService.create(new CreateAssetRequest(
                "Laptop", "TAG-9", "LAPTOP", null, null, "IN_USE", null, null, null)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("Asset tag already in use");
        verifyNoInteractions(userRepository);
    }

    @Test
    void createRejectsMalformedPurchaseDateWithClientError() {
        when(assetRepository.findByAssetTag("TAG-9")).thenReturn(Optional.empty());

        assertThatThrownBy(() -> assetService.create(new CreateAssetRequest(
                "Laptop", "TAG-9", "LAPTOP", null, null, "IN_USE", null, "04/03/2025", null)))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("expected yyyy-MM-dd");
    }

    @Test
    void updateCanClearOptionalAssignmentAndPurchaseDate() {
        Asset existing = new Asset();
        existing.setId(2L);
        existing.setAssetTag("OLD");
        existing.setAssignedUser(new User());
        existing.setPurchaseDate(LocalDate.of(2024, 1, 1));
        when(assetRepository.findById(2L)).thenReturn(Optional.of(existing));
        when(assetRepository.findByAssetTag("NEW")).thenReturn(Optional.empty());

        Asset updated = assetService.update(2L, new UpdateAssetRequest(
                "New laptop", "NEW", "LAPTOP", null, null, "IN_USE", null, null, null));

        assertThat(updated.getAssignedUser()).isNull();
        assertThat(updated.getPurchaseDate()).isNull();
        assertThat(updated.getAssetTag()).isEqualTo("NEW");
    }

    @Test
    void deleteRejectsAssetsThatAreReferencedByTickets() {
        Asset existing = new Asset();
        existing.setId(8L);
        when(assetRepository.findById(8L)).thenReturn(Optional.of(existing));
        when(ticketRepository.existsByAsset_Id(8L)).thenReturn(true);

        assertThatThrownBy(() -> assetService.delete(8L))
                .isInstanceOf(AppException.class)
                .hasMessageContaining("referenced by a ticket");
        org.mockito.Mockito.verify(assetRepository, org.mockito.Mockito.never()).delete(any(Asset.class));
    }

    @Test
    void deleteRemovesAnAssetThatHasNoTicketReferences() {
        Asset existing = new Asset();
        existing.setId(8L);
        when(assetRepository.findById(8L)).thenReturn(Optional.of(existing));
        when(ticketRepository.existsByAsset_Id(8L)).thenReturn(false);

        assetService.delete(8L);

        verify(assetRepository).delete(existing);
    }
}
