package com.opsdesk.service;

import com.opsdesk.domain.Asset;
import com.opsdesk.dto.CreateAssetRequest;
import com.opsdesk.dto.UpdateAssetRequest;
import com.opsdesk.repository.AssetRepository;
import com.opsdesk.repository.UserRepository;
import com.opsdesk.repository.TicketRepository;
import com.opsdesk.service.exception.AppException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.format.DateTimeParseException;
import java.util.List;

@Service
public class AssetService {

    private final AssetRepository assetRepository;
    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;

    public AssetService(AssetRepository assetRepository, UserRepository userRepository,
                        TicketRepository ticketRepository) {
        this.assetRepository = assetRepository;
        this.userRepository = userRepository;
        this.ticketRepository = ticketRepository;
    }

    @Transactional(readOnly = true)
    public Page<Asset> search(String q, String type, String status, Pageable pageable) {
        return assetRepository.search(q, type, status, pageable);
    }

    @Transactional(readOnly = true)
    public Asset getById(Long id) {
        return assetRepository.findById(id).orElseThrow(() -> AppException.notFound("Asset"));
    }

    @Transactional(readOnly = true)
    public List<Asset> listForUser(Long userId) {
        return assetRepository.findByAssignedUserIdOrderByName(userId);
    }

    @Transactional
    public Asset create(CreateAssetRequest req) {
        String normalizedAssetTag = req.assetTag().trim();
        if (assetRepository.findByAssetTag(normalizedAssetTag).isPresent()) {
            throw AppException.conflict("Asset tag already in use: " + normalizedAssetTag);
        }
        Asset a = new Asset();
        applyRequest(a, req);
        return assetRepository.save(a);
    }

    @Transactional
    public Asset update(Long id, UpdateAssetRequest req) {
        Asset a = getById(id);
        String normalizedAssetTag = req.assetTag().trim();
        assetRepository.findByAssetTag(normalizedAssetTag).ifPresent(other -> {
            if (!other.getId().equals(a.getId())) {
                throw AppException.conflict("Asset tag already in use: " + normalizedAssetTag);
            }
        });
        applyRequest(a, req);
        return a;
    }

    @Transactional
    public void delete(Long id) {
        Asset a = getById(id);
        if (ticketRepository.existsByAsset_Id(id)) {
            throw AppException.conflict("This asset is referenced by a ticket and cannot be deleted.");
        }
        assetRepository.delete(a);
    }

    private void applyRequest(Asset a, CreateAssetRequest req) {
        applyRequest(a, req.name(), req.assetTag(), req.assetType(), req.manufacturer(), req.model(),
                req.status(), req.assignedUserId(), req.purchaseDate(), req.notes());
    }

    private void applyRequest(Asset a, UpdateAssetRequest req) {
        applyRequest(a, req.name(), req.assetTag(), req.assetType(), req.manufacturer(), req.model(),
                req.status(), req.assignedUserId(), req.purchaseDate(), req.notes());
    }

    private void applyRequest(Asset a, String name, String assetTag, String assetType,
                              String manufacturer, String model, String status, Long assignedUserId,
                              String purchaseDate, String notes) {
        a.setName(name.trim());
        a.setAssetTag(assetTag.trim());
        a.setAssetType(assetType.trim());
        a.setManufacturer(manufacturer);
        a.setModel(model);
        a.setStatus(status);
        if (assignedUserId != null) {
            a.setAssignedUser(userRepository.findById(assignedUserId)
                    .orElseThrow(() -> AppException.notFound("User")));
        } else {
            a.setAssignedUser(null);
        }
        if (purchaseDate != null && !purchaseDate.isBlank()) {
            try {
                a.setPurchaseDate(LocalDate.parse(purchaseDate));
            } catch (DateTimeParseException pe) {
                throw AppException.badRequest("Invalid purchaseDate (expected yyyy-MM-dd).");
            }
        } else {
            a.setPurchaseDate(null);
        }
        a.setNotes(notes);
    }
}
