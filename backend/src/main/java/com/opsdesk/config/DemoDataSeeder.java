package com.opsdesk.config;

import com.opsdesk.domain.*;
import com.opsdesk.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.OffsetDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

/**
 * Seeds a handful of sample tickets in dev so dashboards have real data
 * to show. Only runs when the `dev` profile is active and there are no
 * tickets yet.
 */
@Component
@Profile("dev")
@Order(20)
public class DemoDataSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DemoDataSeeder.class);

    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;
    private final TicketCategoryRepository categoryRepository;
    private final TicketPriorityRepository priorityRepository;
    private final TicketStatusRepository statusRepository;
    private final TicketHistoryRepository historyRepository;
    private final JdbcTemplate jdbcTemplate;

    public DemoDataSeeder(TicketRepository ticketRepository,
                          UserRepository userRepository,
                          TicketCategoryRepository categoryRepository,
                          TicketPriorityRepository priorityRepository,
                          TicketStatusRepository statusRepository,
                          TicketHistoryRepository historyRepository,
                          JdbcTemplate jdbcTemplate) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
        this.categoryRepository = categoryRepository;
        this.priorityRepository = priorityRepository;
        this.statusRepository = statusRepository;
        this.historyRepository = historyRepository;
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional
    public void run(String... args) {
        if (ticketRepository.count() > 0) {
            log.info("Demo data already present ({} tickets). Skipping seed.", ticketRepository.count());
            return;
        }

        User requester = userRepository.findById(1004L).orElseThrow();
        User requester2 = userRepository.findById(1005L).orElseThrow();
        User tech       = userRepository.findById(1002L).orElseThrow();
        User tech2      = userRepository.findById(1003L).orElseThrow();
        User admin      = userRepository.findById(1001L).orElseThrow();

        TicketCategory hardware = categoryRepository.findByNameIgnoreCase("Hardware").orElseThrow();
        TicketCategory software = categoryRepository.findByNameIgnoreCase("Software").orElseThrow();
        TicketCategory network  = categoryRepository.findByNameIgnoreCase("Network & Access").orElseThrow();
        TicketCategory email    = categoryRepository.findByNameIgnoreCase("Email & Collab").orElseThrow();
        TicketCategory printer  = categoryRepository.findByNameIgnoreCase("Printer & Scanner").orElseThrow();
        TicketCategory onboard  = categoryRepository.findByNameIgnoreCase("Onboarding").orElseThrow();
        TicketCategory other    = categoryRepository.findByNameIgnoreCase("Other").orElseThrow();

        TicketPriority low    = priorityRepository.findByNameIgnoreCase("LOW").orElseThrow();
        TicketPriority medium = priorityRepository.findByNameIgnoreCase("MEDIUM").orElseThrow();
        TicketPriority high   = priorityRepository.findByNameIgnoreCase("HIGH").orElseThrow();
        TicketPriority urgent = priorityRepository.findByNameIgnoreCase("URGENT").orElseThrow();

        TicketStatus newStatus    = statusRepository.findByNameIgnoreCase("NEW").orElseThrow();
        TicketStatus openStatus   = statusRepository.findByNameIgnoreCase("OPEN").orElseThrow();
        TicketStatus progStatus   = statusRepository.findByNameIgnoreCase("IN_PROGRESS").orElseThrow();
        TicketStatus pending     = statusRepository.findByNameIgnoreCase("PENDING").orElseThrow();
        TicketStatus resolved    = statusRepository.findByNameIgnoreCase("RESOLVED").orElseThrow();
        TicketStatus closed      = statusRepository.findByNameIgnoreCase("CLOSED").orElseThrow();

        record SeedSpec(String title, String desc, TicketCategory cat, TicketPriority prio,
                        TicketStatus status, User requester, User assignee, int daysAgo, String resolution) {}

        List<SeedSpec> specs = List.of(
                new SeedSpec("Laptop won't boot after Windows update",
                        "After the cumulative update that ran overnight, the laptop is stuck on the boot logo. Tried two restarts.",
                        hardware, urgent, progStatus, requester, tech, 1, null),
                new SeedSpec("Need VPN access for upcoming trip",
                        "Travelling next week. Please enable the corporate VPN profile on my account.",
                        network, medium, openStatus, requester2, null, 2, null),
                new SeedSpec("Outlook not sending mail",
                        "I can receive emails but sending fails with 0x800CCC13. Happens for all recipients.",
                        email, high, pending, requester, tech2, 3, null),
                new SeedSpec("Request: Adobe Acrobat Pro license",
                        "Need it for editing scanned PDFs for the audit deliverable.",
                        software, low, newStatus, requester2, null, 0, null),
                new SeedSpec("Printer on 2nd floor is offline",
                        "HP LaserJet M404 shows offline in the print queue.",
                        printer, medium, resolved, requester, tech, 5,
                        "Replaced network cable and re-added the printer port. Test page printed successfully."),
                new SeedSpec("Onboard new starter — equipment request",
                        "Please prepare a laptop, monitor and dock for the new starter joining Monday.",
                        onboard, medium, openStatus, admin, null, 4, null),
                new SeedSpec("Wi-Fi keeps disconnecting in meeting room B",
                        "Multiple users report dropouts. Signal strength looks fine.",
                        network, high, progStatus, requester2, tech2, 6, null),
                new SeedSpec("General advice: best practice for shared docs",
                        "Not sure if we should use Teams or SharePoint for the new project folder.",
                        other, low, closed, requester, tech, 9,
                        "Recommended SharePoint for document library + Teams for chat and meetings."),
                new SeedSpec("Antivirus alert keeps popping up",
                        "A window about 'security scan' appears every few minutes. Looks suspicious.",
                        software, high, resolved, requester, tech, 7,
                        "Removed a PUA bundle and ran a full scan. Verified clean."),
                new SeedSpec("New phone for on-call rotation",
                        "Current phone battery is failing. Please allocate a replacement.",
                        hardware, medium, openStatus, requester2, null, 1, null)
        );

        OffsetDateTime now = OffsetDateTime.now();
        for (SeedSpec s : specs) {
            Ticket t = new Ticket();
            long ticketNumber = jdbcTemplate.queryForObject("SELECT nextval('ops_ticket_number_seq')", Long.class);
            t.setTicketNumber(String.format("OPS-%06d", ticketNumber));
            t.setTitle(s.title());
            t.setDescription(s.desc());
            t.setCategory(s.cat());
            t.setPriority(s.prio());
            t.setStatus(s.status());
            t.setRequester(s.requester());
            t.setAssignedTo(s.assignee());
            OffsetDateTime created = now.minus(s.daysAgo(), ChronoUnit.DAYS);
            t.setCreatedAt(created);
            t.setUpdatedAt(created);
            if (s.status().getName().equals("RESOLVED") || s.status().getName().equals("CLOSED")) {
                OffsetDateTime resolvedAt = created.plusHours(2);
                t.setResolvedAt(resolvedAt);
                if (s.status().getName().equals("CLOSED")) {
                    t.setClosedAt(resolvedAt.plusHours(1));
                }
                t.setResolutionNotes(s.resolution());
            }
            ticketRepository.save(t);

            history(tech, t, "CREATED", null, null, "Ticket created");
            if (s.assignee() != null) {
                history(s.assignee(), t, "ASSIGNED", null, s.assignee().getFullName(), "Assigned");
            }
            if (s.status().getName().equals("RESOLVED") || s.status().getName().equals("CLOSED")) {
                history(s.assignee() != null ? s.assignee() : tech, t, "STATUS_CHANGED",
                        "OPEN", s.status().getName(), "Resolved");
            }
        }
        log.info("Seeded {} demo tickets.", specs.size());
    }

    private void history(User actor, Ticket t, String action, String from, String to, String note) {
        TicketHistory h = new TicketHistory();
        h.setTicket(t);
        h.setActor(actor);
        h.setAction(action);
        h.setFromValue(from);
        h.setToValue(to);
        h.setNote(note);
        // Use repo directly so caller can stay simple
        ThreadLocalRandom rnd = ThreadLocalRandom.current();
        h.setCreatedAt(t.getCreatedAt().plusMinutes(rnd.nextInt(1, 30)));
        historyRepository.save(h);
    }
}
