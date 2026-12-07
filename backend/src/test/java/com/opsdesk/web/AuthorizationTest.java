package com.opsdesk.web;

import com.opsdesk.config.SecurityConfig;
import com.opsdesk.domain.Role;
import com.opsdesk.domain.User;
import com.opsdesk.repository.UserRepository;
import com.opsdesk.security.OpsUserDetailsService;
import com.opsdesk.security.UserPrincipal;
import com.opsdesk.security.RestAccessDeniedHandler;
import com.opsdesk.security.RestAuthenticationEntryPoint;
import com.opsdesk.service.AssetService;
import com.opsdesk.service.CategoryService;
import com.opsdesk.service.DashboardService;
import com.opsdesk.service.TicketCommentService;
import com.opsdesk.service.TicketService;
import com.opsdesk.service.UserService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.boot.test.mock.mockito.MockBean;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.mock.web.MockCookie;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.cookie;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;

/**
 * Lightweight authorization tests at the MVC layer. Verifies that
 *  - unauthenticated callers get 401
 *  - a REQUESTER cannot hit the admin-only /api/users endpoints
 *  - a TECHNICIAN cannot hit admin-only DELETE on /api/assets
 *
 * Uses {@code @WithMockUser} which is fast and reliable for proving
 * the @PreAuthorize wiring is in place. Service-layer behaviour is
 * covered by the unit tests.
 */
@WebMvcTest(controllers = {
        AuthController.class, TicketController.class, UserController.class,
        CategoryController.class, AssetController.class, DashboardController.class
})
@Import({SecurityConfig.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class,
        AuthorizationTest.AuthenticationManagerTestConfiguration.class})
class AuthorizationTest {

    @Autowired MockMvc mvc;

    @MockBean UserService userService;
    @MockBean TicketService ticketService;
    @MockBean TicketCommentService ticketCommentService;
    @MockBean com.opsdesk.repository.TicketCommentRepository ticketCommentRepository;
    @MockBean CategoryService categoryService;
    @MockBean AssetService assetService;
    @MockBean DashboardService dashboardService;
    @MockBean OpsUserDetailsService opsUserDetailsService;
    @MockBean UserRepository userRepository;
    @Autowired @Qualifier("testAuthenticationManager") AuthenticationManager authenticationManager;

    @TestConfiguration
    static class AuthenticationManagerTestConfiguration {
        @Bean
        @Primary
        AuthenticationManager testAuthenticationManager() {
            return org.mockito.Mockito.mock(AuthenticationManager.class);
        }
    }

    @Test
    void unauthenticatedRequestsAre401() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isUnauthorized());
        mvc.perform(get("/api/tickets")).andExpect(status().isUnauthorized());
    }

    @Test
    @WithMockUser(username = "u@x", roles = "REQUESTER")
    void requesterCannotListUsers() throws Exception {
        mvc.perform(get("/api/users")).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "u@x", roles = "TECHNICIAN")
    void technicianCannotDeleteAssets() throws Exception {
        mvc.perform(delete("/api/assets/1").with(validCsrf())).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(username = "requester@x", roles = "REQUESTER")
    void requesterCannotReadTheStaffAssetInventory() throws Exception {
        mvc.perform(get("/api/assets")).andExpect(status().isForbidden());
        mvc.perform(get("/api/assets/1")).andExpect(status().isForbidden());
        verifyNoInteractions(assetService);
    }

    @Test
    void requesterCanReadOnlyTheirOwnAssignedAssets() throws Exception {
        var principal = userDetails(101L, "REQUESTER");
        when(assetService.listForUser(101L)).thenReturn(java.util.List.of());

        mvc.perform(get("/api/assets/by-user/101").with(user(principal)))
                .andExpect(status().isOk());
        mvc.perform(get("/api/assets/by-user/102").with(user(principal)))
                .andExpect(status().isForbidden());

        verify(assetService).listForUser(101L);
    }

    @Test
    void requesterCanReadTheirOwnUserProfileOnly() throws Exception {
        var principal = userDetails(101L, "REQUESTER");
        User user = new User();
        user.setId(101L);
        user.setEmail("requester@example.test");
        user.setFullName("Test Requester");
        user.setRole(role("REQUESTER"));
        user.setActive(true);
        when(userService.getById(101L)).thenReturn(user);

        mvc.perform(get("/api/users/101").with(user(principal)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(101));
        mvc.perform(get("/api/users/102").with(user(principal)))
                .andExpect(status().isForbidden());

        verify(userService).getById(101L);
    }

    @Test
    @WithMockUser(username = "requester@x", roles = "REQUESTER")
    void authenticatedUserCanUpdateOnlyTheirOwnProfileEndpoint() throws Exception {
        User user = new User();
        user.setId(101L);
        user.setEmail("new.requester@example.test");
        user.setFullName("New Requester");
        user.setRole(role("REQUESTER"));
        user.setActive(true);
        when(userService.updateOwnProfile(any())).thenReturn(user);

        mvc.perform(put("/api/auth/profile").with(validCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"email\":\"new.requester@example.test\",\"fullName\":\"New Requester\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("new.requester@example.test"));

        verify(userService).updateOwnProfile(any());
    }

    @Test
    @WithMockUser(username = "admin@x", roles = "ADMIN")
    void adminCanReachDashboard() throws Exception {
        mvc.perform(get("/api/dashboard")).andExpect(status().isOk());
    }

    @Test
    void unauthenticatedUserCannotCreateTicketEvenWithValidCsrf() throws Exception {
        mvc.perform(post("/api/tickets").with(validCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validTicketJson()))
                .andExpect(status().isUnauthorized());
        verify(ticketService, never()).create(any());
    }

    @Test
    @WithMockUser(username = "requester@x", roles = "REQUESTER")
    void requesterCanReachTicketCreationEndpoint() throws Exception {
        mvc.perform(post("/api/tickets").with(validCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validTicketJson()))
                .andExpect(status().isCreated());
        verify(ticketService).create(any());
    }

    @Test
    @WithMockUser(username = "tech@x", roles = "TECHNICIAN")
    void technicianCanReachTicketCreationEndpoint() throws Exception {
        mvc.perform(post("/api/tickets").with(validCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(validTicketJson()))
                .andExpect(status().isCreated());
        verify(ticketService).create(any());
    }

    @Test
    @WithMockUser(username = "requester@x", roles = "REQUESTER")
    void missingTicketFieldsReturnConsistentValidationDetails() throws Exception {
        mvc.perform(post("/api/tickets").with(validCsrf())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_PROBLEM_JSON))
                .andExpect(jsonPath("$.title").value("Validation failed"))
                .andExpect(jsonPath("$.errors.title[0]").exists())
                .andExpect(jsonPath("$.errors.description[0]").exists())
                .andExpect(jsonPath("$.errors.category[0]").exists())
                .andExpect(jsonPath("$.errors.priority[0]").exists());
        verify(ticketService, never()).create(any());
    }

    @Test
    void csrfEndpointReturnsTokenAndReadableCookie() throws Exception {
        mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andExpect(cookie().exists("XSRF-TOKEN"))
                .andExpect(jsonPath("$.headerName").value("X-XSRF-TOKEN"))
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    @WithMockUser(username = "u@x", roles = "REQUESTER")
    void unsafeRequestRequiresMatchingCookieAndHeaderToken() throws Exception {
        var result = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        MockCookie csrfCookie = new MockCookie("XSRF-TOKEN", result.getResponse().getCookie("XSRF-TOKEN").getValue());
        String csrfToken = result.getResponse().getCookie("XSRF-TOKEN").getValue();

        mvc.perform(post("/api/auth/logout").cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken))
                .andExpect(status().isOk());
        mvc.perform(post("/api/auth/logout").cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", "wrong-token"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/auth/logout"))
                .andExpect(status().isForbidden());
    }

    @Test
    void loginPersistsAuthenticationInSessionAndLogoutInvalidatesIt() throws Exception {
        User user = new User();
        user.setId(42L);
        user.setEmail("casey@example.test");
        user.setFullName("Casey Requester");
        user.setActive(true);
        Role role = new Role();
        role.setId(3L);
        role.setName("REQUESTER");
        user.setRole(role);

        var details = new OpsUserDetailsService.OpsUserDetails(new UserPrincipal(user));
        var authenticated = new UsernamePasswordAuthenticationToken(details, null, details.getAuthorities());
        when(authenticationManager.authenticate(any())).thenReturn(authenticated);

        var csrfResult = mvc.perform(get("/api/auth/csrf"))
                .andExpect(status().isOk())
                .andReturn();
        String csrfToken = csrfResult.getResponse().getCookie("XSRF-TOKEN").getValue();
        MockCookie csrfCookie = new MockCookie("XSRF-TOKEN", csrfToken);

        var loginResult = mvc.perform(post("/api/auth/login")
                        .cookie(csrfCookie)
                        .header("X-XSRF-TOKEN", csrfToken)
                        .contentType("application/json")
                        .content("{\"email\":\"casey@example.test\",\"password\":\"test-only\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("casey@example.test"))
                .andReturn();

        MockHttpSession session = (MockHttpSession) loginResult.getRequest().getSession(false);
        org.junit.jupiter.api.Assertions.assertNotNull(session);
        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fullName").value("Casey Requester"));

        var refreshedCsrf = mvc.perform(get("/api/auth/csrf").session(session))
                .andExpect(status().isOk())
                .andReturn();
        String logoutToken = refreshedCsrf.getResponse().getCookie("XSRF-TOKEN").getValue();
        mvc.perform(post("/api/auth/logout")
                        .session(session)
                        .cookie(new MockCookie("XSRF-TOKEN", logoutToken))
                        .header("X-XSRF-TOKEN", logoutToken))
                .andExpect(status().isOk());

        mvc.perform(get("/api/auth/me").session(session))
                .andExpect(status().isUnauthorized());
    }

    private static String validTicketJson() {
        return "{\"title\":\"Laptop connectivity issue\","
                + "\"description\":\"The laptop cannot connect to office Wi-Fi.\","
                + "\"category\":\"Hardware\",\"priority\":\"LOW\","
                + "\"assetId\":null,\"assignedToId\":null}";
    }

    private static RequestPostProcessor validCsrf() {
        return request -> {
            request.setCookies(new MockCookie("XSRF-TOKEN", "authorization-test-token"));
            request.addHeader("X-XSRF-TOKEN", "authorization-test-token");
            return request;
        };
    }

    private static OpsUserDetailsService.OpsUserDetails userDetails(Long id, String roleName) {
        User user = new User();
        user.setId(id);
        user.setEmail("user" + id + "@example.test");
        user.setFullName("Test User");
        user.setPasswordHash("not-used");
        user.setActive(true);
        user.setRole(role(roleName));
        return new OpsUserDetailsService.OpsUserDetails(new UserPrincipal(user));
    }

    private static Role role(String name) {
        Role role = new Role();
        role.setId((long) name.hashCode());
        role.setName(name);
        return role;
    }
}
