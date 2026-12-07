package com.opsdesk.repository;

import com.opsdesk.domain.*;
import com.opsdesk.service.mapper.Mappers;
import com.opsdesk.dto.CommentView;
import jakarta.persistence.EntityManager;
import jakarta.persistence.Persistence;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.flyway.FlywayAutoConfiguration;
import org.springframework.boot.autoconfigure.jdbc.DataSourceAutoConfiguration;
import org.springframework.boot.autoconfigure.orm.jpa.HibernateJpaAutoConfiguration;
import org.springframework.boot.test.autoconfigure.jdbc.AutoConfigureTestDatabase;
import org.springframework.boot.test.autoconfigure.orm.jpa.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.domain.PageRequest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.TestPropertySource;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Repository search smoke test using H2 in PostgreSQL mode. The Flyway
 * migration paths are disabled here; the test creates the schema
 * directly using JPA so it does not need a running PostgreSQL.
 */
@DataJpaTest
@AutoConfigureTestDatabase
@Import({})
@ActiveProfiles("test")
@TestPropertySource(properties = {
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.flyway.enabled=false",
        "spring.datasource.url=jdbc:h2:mem:opsdesk;MODE=PostgreSQL;DB_CLOSE_DELAY=-1"
})
class TicketRepositoryIT {

    @Autowired TicketRepository ticketRepository;
    @Autowired TicketHistoryRepository historyRepository;
    @Autowired TicketCommentRepository commentRepository;
    @Autowired UserRepository userRepository;
    @Autowired RoleRepository roleRepository;
    @Autowired TicketCategoryRepository categoryRepository;
    @Autowired TicketPriorityRepository priorityRepository;
    @Autowired TicketStatusRepository statusRepository;
    @Autowired AssetRepository assetRepository;
    @Autowired JdbcTemplate jdbcTemplate;
    @Autowired EntityManager entityManager;

    private User alice;
    private User tech;
    private TicketCategory hardware;
    private TicketPriority medium;
    private TicketStatus openStatus;

    @BeforeEach
    void setUp() {
        jdbcTemplate.execute("CREATE SEQUENCE IF NOT EXISTS ops_ticket_number_seq START WITH 1");
        Role requesterRole = newRole("REQUESTER");
        Role techRole = newRole("TECHNICIAN");
        roleRepository.save(requesterRole);
        roleRepository.save(techRole);

        alice = user("alice@x", "Alice", requesterRole);
        tech = user("tech@x", "Tech", techRole);
        userRepository.save(alice);
        userRepository.save(tech);

        hardware = newCategory("Hardware");
        categoryRepository.save(hardware);
        medium = newPriority("MEDIUM");
        priorityRepository.save(medium);
        openStatus = newStatus("OPEN");
        statusRepository.save(openStatus);

        Ticket t1 = ticket("OPS-000001", "Wi-Fi broken", hardware, medium, openStatus, alice, tech);
        Ticket t2 = ticket("OPS-000002", "Outlook broken", hardware, medium, openStatus, alice, null);
        ticketRepository.save(t1);
        ticketRepository.save(t2);
    }

    @Test
    void searchByRequesterFindsOwnTickets() {
        var page = ticketRepository.search(alice.getId(), null, null, null, null, null, null,
                null, null, PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void searchByTextMatchesTitle() {
        var page = ticketRepository.search(null, null, "Wi-Fi", null, null, null, null,
                null, null, PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(1);
    }

    @Test
    void searchByStatusAndAssignee() {
        var page = ticketRepository.search(null, null, null, "OPEN", null, null, null,
                null, null, PageRequest.of(0, 10));
        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void searchCanFilterForUnassignedTickets() {
        var page = ticketRepository.search(null, null, null, null, null, null, "__unassigned__",
                null, null, PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(1);
        assertThat(page.getContent()).extracting(Ticket::getTicketNumber).containsExactly("OPS-000002");
    }

    @Test
    void countsReflectActualData() {
        assertThat(ticketRepository.countOpen()).isEqualTo(2);
        assertThat(ticketRepository.countUnassignedOpen()).isEqualTo(1);
        assertThat(ticketRepository.countOpenForAssignee(tech.getId())).isEqualTo(1);
    }

    @Test
    void ticketNumberSequenceAllocatesDistinctConsecutiveValues() {
        long first = ticketRepository.nextTicketNumberValue();
        long second = ticketRepository.nextTicketNumberValue();
        assertThat(second).isEqualTo(first + 1);
    }

    @Test
    void ticketNumberSequenceRemainsUniqueUnderConcurrentAllocation() throws Exception {
        ExecutorService executor = Executors.newFixedThreadPool(8);
        try {
            List<Future<Long>> futures = new ArrayList<>();
            for (int i = 0; i < 40; i++) {
                futures.add(executor.submit(ticketRepository::nextTicketNumberValue));
            }
            List<Long> values = new ArrayList<>();
            for (Future<Long> future : futures) values.add(future.get());

            assertThat(values).hasSize(40).doesNotHaveDuplicates();
        } finally {
            executor.shutdownNow();
        }
    }

    @Test
    void detailQueryFetchesLazyReferencesNeededByTheResponseMapper() {
        Ticket persisted = ticketRepository.findByTicketNumber("OPS-000001").orElseThrow();
        entityManager.flush();
        entityManager.clear();

        Ticket loaded = ticketRepository.findByIdWithDetails(persisted.getId()).orElseThrow();
        var persistence = entityManager.getEntityManagerFactory().getPersistenceUnitUtil();
        assertThat(persistence.isLoaded(loaded, "status")).isTrue();
        assertThat(persistence.isLoaded(loaded, "priority")).isTrue();
        assertThat(persistence.isLoaded(loaded, "category")).isTrue();
        assertThat(persistence.isLoaded(loaded, "requester")).isTrue();
        assertThat(persistence.isLoaded(loaded, "assignedTo")).isTrue();
        assertThat(persistence.isLoaded(loaded, "asset")).isTrue();
        assertThat(Mappers.toTicketDetail(loaded).requesterName()).isEqualTo("Alice");
    }

    @Test
    void historyQueryFetchesActorAndMapsTheActorName() {
        Ticket ticket = ticketRepository.findByTicketNumber("OPS-000001").orElseThrow();
        TicketHistory history = new TicketHistory();
        history.setTicket(ticket);
        history.setActor(alice);
        history.setAction("CREATED");
        history.setNote("Ticket created");
        history.setCreatedAt(OffsetDateTime.now());
        historyRepository.save(history);
        entityManager.flush();
        entityManager.clear();

        TicketHistory loaded = historyRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getId()).getFirst();

        assertThat(Persistence.getPersistenceUtil().isLoaded(loaded, "actor")).isTrue();
        assertThat(Mappers.toHistoryView(loaded).actorName()).isEqualTo("Alice");
    }

    @Test
    void commentQueryFetchesAuthorNeededByTheResponseMapper() {
        Ticket ticket = ticketRepository.findByTicketNumber("OPS-000001").orElseThrow();
        TicketComment comment = new TicketComment();
        comment.setTicket(ticket);
        comment.setAuthor(alice);
        comment.setBody("Comment mapping regression fixture.");
        comment.setInternalNote(true);
        commentRepository.saveAndFlush(comment);
        entityManager.clear();

        TicketComment loaded = commentRepository.findByTicketIdOrderByCreatedAtAsc(ticket.getId()).getFirst();

        assertThat(entityManager.getEntityManagerFactory().getPersistenceUnitUtil()
                .isLoaded(loaded, "author")).isTrue();
        CommentView view = Mappers.toCommentView(loaded);
        assertThat(view.authorName()).isEqualTo("Alice");
        assertThat(view.internal()).isTrue();
    }

    @Test
    void ticketSearchLoadsReferencesNeededByTheSummaryMapper() {
        entityManager.flush();
        entityManager.clear();

        Ticket loaded = ticketRepository.search(null, null, null, null, null, null, null,
                null, null, PageRequest.of(0, 10)).getContent().getFirst();

        var persistence = entityManager.getEntityManagerFactory().getPersistenceUnitUtil();
        assertThat(persistence.isLoaded(loaded, "status")).isTrue();
        assertThat(persistence.isLoaded(loaded, "priority")).isTrue();
        assertThat(persistence.isLoaded(loaded, "category")).isTrue();
        assertThat(persistence.isLoaded(loaded, "requester")).isTrue();
        assertThat(persistence.isLoaded(loaded, "assignedTo")).isTrue();
        assertThat(Mappers.toTicketSummary(loaded).requesterName()).isEqualTo("Alice");
        assertThat(Mappers.toTicketSummary(loaded).status()).isEqualTo("OPEN");
    }

    @Test
    void assetReadQueriesLoadOwnerForSummaryAndDetailResponses() {
        Asset asset = new Asset();
        asset.setName("Audit laptop");
        asset.setAssetTag("AUDIT-ASSET-1");
        asset.setAssetType("LAPTOP");
        asset.setAssignedUser(alice);
        asset = assetRepository.save(asset);
        entityManager.flush();
        entityManager.clear();

        Asset searched = assetRepository.search(null, null, null, PageRequest.of(0, 10))
                .getContent().getFirst();
        Asset assigned = assetRepository.findByAssignedUserIdOrderByName(alice.getId()).getFirst();
        Asset detail = assetRepository.findById(asset.getId()).orElseThrow();

        assertThat(Persistence.getPersistenceUtil().isLoaded(searched, "assignedUser")).isTrue();
        assertThat(Persistence.getPersistenceUtil().isLoaded(assigned, "assignedUser")).isTrue();
        assertThat(Persistence.getPersistenceUtil().isLoaded(detail, "assignedUser")).isTrue();
        assertThat(Mappers.toAssetSummary(searched).assignedUserName()).isEqualTo("Alice");
        assertThat(Mappers.toAssetDetail(detail).assignedUserName()).isEqualTo("Alice");
    }

    @Test
    void userReadQueriesLoadRoleForSummaryAndDetailResponses() {
        entityManager.flush();
        entityManager.clear();

        User searched = userRepository.search("alice@x", null, null, PageRequest.of(0, 10))
                .getContent().getFirst();
        User detail = userRepository.findById(alice.getId()).orElseThrow();

        assertThat(Persistence.getPersistenceUtil().isLoaded(searched, "role")).isTrue();
        assertThat(Persistence.getPersistenceUtil().isLoaded(detail, "role")).isTrue();
        assertThat(Mappers.toSummary(searched).role()).isEqualTo("REQUESTER");
        assertThat(Mappers.toDetail(detail).role()).isEqualTo("REQUESTER");
    }

    @Test
    void searchWithNullDateFiltersUsesTheDefaultWindow() {
        var page = ticketRepository.search(null, null, null, null, null, null, null,
                null, null, PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void searchRespectsNonNullDateFilters() {
        OffsetDateTime now = OffsetDateTime.now();
        var page = ticketRepository.search(null, null, null, null, null, null, null,
                now.minusDays(1), now.plusDays(1), PageRequest.of(0, 10));

        assertThat(page.getTotalElements()).isEqualTo(2);
    }

    @Test
    void avgResolutionSecondsIncludesValidResolvedTicket() {
        TicketStatus resolvedStatus = newStatus("RESOLVED");
        statusRepository.save(resolvedStatus);

        OffsetDateTime created = OffsetDateTime.now().minusDays(5);
        Ticket t = ticket("OPS-000010", "Resolved ticket", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(t, created, created.plusHours(4));

        Double avg = ticketRepository.avgResolutionSecondsSince(OffsetDateTime.now().minusDays(30));
        assertThat(avg).isNotNull();
        assertThat(avg.longValue()).isEqualTo(4L * 3600L);
    }

    @Test
    void avgResolutionSecondsExcludesTicketWithResolvedBeforeCreated() {
        TicketStatus resolvedStatus = newStatus("RESOLVED");
        statusRepository.save(resolvedStatus);

        OffsetDateTime created = OffsetDateTime.now().minusDays(5);
        Ticket invalid = ticket("OPS-000011", "Invalid timestamps", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(invalid, created, created.minusHours(2));

        Ticket valid = ticket("OPS-000012", "Valid ticket", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(valid, created, created.plusHours(4));

        Double avg = ticketRepository.avgResolutionSecondsSince(OffsetDateTime.now().minusDays(30));
        assertThat(avg).isNotNull();
        assertThat(avg.longValue()).isEqualTo(4L * 3600L);
    }

    @Test
    void avgResolutionSecondsExcludesUnresolvedTickets() {
        TicketStatus resolvedStatus = newStatus("RESOLVED");
        statusRepository.save(resolvedStatus);

        OffsetDateTime created = OffsetDateTime.now().minusDays(5);
        Ticket unresolved = ticket("OPS-000013", "Still open", hardware, medium, openStatus, alice, tech);
        saveWithTimestamps(unresolved, created, null);

        Ticket resolved = ticket("OPS-000014", "Resolved properly", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(resolved, created, created.plusHours(3));

        Double avg = ticketRepository.avgResolutionSecondsSince(OffsetDateTime.now().minusDays(30));
        assertThat(avg).isNotNull();
        assertThat(avg.longValue()).isEqualTo(3L * 3600L);
    }

    @Test
    void avgResolutionSecondsExcludesMissingResolvedAt() {
        TicketStatus resolvedStatus = newStatus("RESOLVED");
        statusRepository.save(resolvedStatus);

        OffsetDateTime created = OffsetDateTime.now().minusDays(5);
        Ticket noResolvedAt = ticket("OPS-000015", "Resolved status but no timestamp", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(noResolvedAt, created, null);

        Ticket valid = ticket("OPS-000016", "Has timestamp", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(valid, created, created.plusHours(6));

        Double avg = ticketRepository.avgResolutionSecondsSince(OffsetDateTime.now().minusDays(30));
        assertThat(avg).isNotNull();
        assertThat(avg.longValue()).isEqualTo(6L * 3600L);
    }

    @Test
    void avgResolutionSecondsByRequesterExcludesInvalidDurations() {
        TicketStatus resolvedStatus = newStatus("RESOLVED");
        statusRepository.save(resolvedStatus);

        OffsetDateTime created = OffsetDateTime.now().minusDays(5);
        Ticket invalid = ticket("OPS-000017", "Invalid requester ticket", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(invalid, created, created.minusHours(1));

        Ticket valid = ticket("OPS-000018", "Valid requester ticket", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(valid, created, created.plusHours(5));

        Double avg = ticketRepository.avgResolutionSecondsByRequesterSince(alice.getId(),
                OffsetDateTime.now().minusDays(30));
        assertThat(avg).isNotNull();
        assertThat(avg.longValue()).isEqualTo(5L * 3600L);
    }

    @Test
    void avgResolutionSecondsReturnsNullWhenNoValidTickets() {
        TicketStatus resolvedStatus = newStatus("RESOLVED");
        statusRepository.save(resolvedStatus);

        OffsetDateTime created = OffsetDateTime.now().minusDays(5);
        Ticket onlyInvalid = ticket("OPS-000019", "Only invalid", hardware, medium, resolvedStatus, alice, tech);
        saveWithTimestamps(onlyInvalid, created, created.minusHours(3));

        Double avg = ticketRepository.avgResolutionSecondsSince(OffsetDateTime.now().minusDays(30));
        assertThat(avg).isNull();
    }

    private Ticket saveWithTimestamps(Ticket t, OffsetDateTime created, OffsetDateTime resolvedAt) {
        ticketRepository.save(t);
        entityManager.flush();
        if (resolvedAt != null) {
            jdbcTemplate.update(
                    "UPDATE tickets SET created_at = ?, resolved_at = ? WHERE id = ?",
                    created, resolvedAt, t.getId()
            );
        } else {
            jdbcTemplate.update(
                    "UPDATE tickets SET created_at = ?, resolved_at = NULL WHERE id = ?",
                    created, t.getId()
            );
        }
        entityManager.clear();
        return t;
    }

    private static Role newRole(String name) {
        Role r = new Role();
        r.setName(name);
        return r;
    }

    private static User user(String email, String name, Role role) {
        User u = new User();
        u.setEmail(email);
        u.setFullName(name);
        u.setRole(role);
        u.setPasswordHash("x");
        u.setActive(true);
        return u;
    }

    private static TicketCategory newCategory(String name) {
        TicketCategory c = new TicketCategory();
        c.setName(name);
        c.setDescription("");
        c.setActive(true);
        return c;
    }

    private static TicketPriority newPriority(String name) {
        TicketPriority p = new TicketPriority();
        p.setName(name);
        p.setWeight(20);
        return p;
    }

    private static TicketStatus newStatus(String name) {
        TicketStatus s = new TicketStatus();
        s.setName(name);
        s.setWeight(20);
        return s;
    }

    private static Ticket ticket(String number, String title, TicketCategory cat,
                                 TicketPriority prio, TicketStatus status,
                                 User requester, User assignee) {
        Ticket t = new Ticket();
        t.setTicketNumber(number);
        t.setTitle(title);
        t.setDescription("desc");
        t.setCategory(cat);
        t.setPriority(prio);
        t.setStatus(status);
        t.setRequester(requester);
        t.setAssignedTo(assignee);
        OffsetDateTime now = OffsetDateTime.now();
        t.setCreatedAt(now);
        t.setUpdatedAt(now);
        return t;
    }
}
