package com.example.shop.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.boot.webmvc.test.autoconfigure.MockMvcBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.cloud.stream.binder.test.EnableTestBinder;
import org.springframework.cloud.stream.binder.test.OutputDestination;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.messaging.Message;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.example.shop.user.model.EmailPurpose;
import com.example.shop.user.repository.EmailTokenRepository;
import com.example.shop.user.repository.UserRepository;

/** Full application against a real Postgres (Testcontainers, needs Docker); the test binder replaces RabbitMQ. */
@SpringBootTest
@AutoConfigureMockMvc
@EnableTestBinder
@ActiveProfiles("test")
@Testcontainers
class UserServiceIntegrationTest {

    /** Calls come from an admin, as the gateway would send them, unless a test says otherwise. */
    @TestConfiguration
    static class CalledByAnAdmin {
        @Bean
        MockMvcBuilderCustomizer adminHeaders() {
            return builder -> builder.defaultRequest(get("/")
                    .header("X-User-Email", "admin@example.com").header("X-User-Role", "ADMIN"));
        }
    }

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    MockMvc mvc;
    @Autowired
    UserRepository users;
    @Autowired
    EmailTokenRepository tokens;
    @Autowired
    OutputDestination output;
    @Autowired
    JdbcTemplate jdbc;

    @BeforeEach
    void forgetEarlierEmails() {
        output.clear();
    }

    @Test
    void seedsAnAdminAndCustomers() throws Exception {
        mvc.perform(get("/users/1"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("admin@example.com"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        mvc.perform(get("/users"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$[0].id").value(1))
                .andExpect(jsonPath("$.length()").value(greaterThan(2)));
    }

    @Test
    void onlyAdminsSeeAndChangeUsers() throws Exception {
        for (MockHttpServletRequestBuilder request : List.of(get("/users"), get("/users/1"), post("/users/2/deactivate"),
                put("/users/2").contentType(MediaType.APPLICATION_JSON).content(body("ana@example.com", "Ana", "ADMIN")))) {
            mvc.perform(request.header("X-User-Role", "CUSTOMER")).andExpect(status().isForbidden());
        }
        mvc.perform(get("/users/2"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void createsChangesAndDeactivatesAUser() throws Exception {
        long id = create("cara@example.com", "CUSTOMER");
        assertThat(id).isGreaterThan(3);

        mvc.perform(put("/users/{id}", id).contentType(MediaType.APPLICATION_JSON)
                        .content(body("cara.lim@example.com", "Cara Lim", "ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(post("/users/{id}/deactivate", id)).andExpect(status().isOk());

        mvc.perform(get("/users/{id}", id))
                .andExpect(jsonPath("$.email").value("cara.lim@example.com"))
                .andExpect(jsonPath("$.fullName").value("Cara Lim"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.status").value("DEACTIVATED"));

        mvc.perform(post("/users/{id}/activate", id))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("ACTIVE"));
        // Leave the seeded admin as the only one for the other tests.
        mvc.perform(post("/users/{id}/deactivate", id)).andExpect(status().isOk());
    }

    @Test
    void googleSignInLinksByEmailOnceAndThenByGoogleId() throws Exception {
        googleSignIn("g-ana", "Ana@example.com").andExpect(jsonPath("$.id").value(2));
        googleSignIn("g-ana", "ana.new@gmail.com").andExpect(jsonPath("$.id").value(2))
                .andExpect(jsonPath("$.email").value("ana@example.com"))
                .andExpect(jsonPath("$.googleSubject").doesNotExist());
        googleSignIn("g-other", "ana@example.com").andExpect(status().isConflict());
        googleSignIn("g-new", "dewi@gmail.com").andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void signsUpAndThenSignsInWithThePassword() throws Exception {
        signUp("Eka@Example.com", "eka-secret-1")
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value("eka@example.com"))
                .andExpect(jsonPath("$.role").value("CUSTOMER"))
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        assertThat(users.findByEmail("eka@example.com").orElseThrow().getPasswordHash())
                .startsWith("{pbkdf2").doesNotContain("eka-secret-1");
        passwordSignIn("EKA@example.com", "eka-secret-1").andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("eka@example.com"));
        passwordSignIn("eka@example.com", "eka-secret-2").andExpect(status().isUnauthorized());
        passwordSignIn("nobody@example.com", "eka-secret-1").andExpect(status().isUnauthorized());
    }

    @Test
    void signUpCannotTakeOverAnExistingAccountOrChooseARole() throws Exception {
        signUp("admin@example.com", "my-password").andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("There is already an account with this email. Log in instead."));
        passwordSignIn("admin@example.com", "my-password").andExpect(status().isUnauthorized());

        mvc.perform(post("/sign-up").contentType(MediaType.APPLICATION_JSON).content("""
                        {"email":"sly@example.com","fullName":"Sly","password":"sly-secret","role":"ADMIN"}"""))
                .andExpect(jsonPath("$.role").value("CUSTOMER"));
    }

    @Test
    void rejectsInvalidSignUps() throws Exception {
        signUp("not-an-email", "long-enough").andExpect(status().isBadRequest());
        signUp("short@example.com", "1234567").andExpect(status().isBadRequest());
        signUp("long@example.com", "x".repeat(129)).andExpect(status().isBadRequest());
    }

    @Test
    void googleSignInRemovesAPasswordSetBySomeoneElse() throws Exception {
        signUp("fajar@gmail.com", "squatter-1").andExpect(status().isCreated());

        googleSignIn("g-fajar", "fajar@gmail.com").andExpect(status().isOk());

        passwordSignIn("fajar@gmail.com", "squatter-1").andExpect(status().isUnauthorized());
    }

    @Test
    void theEmailedLinkVerifiesTheAddressOnce() throws Exception {
        signUp("gita@example.com", "gita-secret").andExpect(jsonPath("$.emailVerified").value(false));
        String token = emailedToken("VERIFY_EMAIL", "gita@example.com");
        passwordSignIn("gita@example.com", "gita-secret").andExpect(jsonPath("$.emailVerified").value(false));

        send("/verify-email", "token", "x" + token).andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("This link has expired or was already used. Ask for a new one."));
        send("/verify-email", "token", token).andExpect(status().isNoContent());
        passwordSignIn("gita@example.com", "gita-secret").andExpect(jsonPath("$.emailVerified").value(true));
        send("/verify-email", "token", token).andExpect(status().isBadRequest());
    }

    @Test
    void aNewVerificationLinkReplacesTheOldOneButNotWithinAMinute() throws Exception {
        signUp("hadi@example.com", "hadi-secret").andExpect(status().isCreated());
        String first = emailedToken("VERIFY_EMAIL", "hadi@example.com");

        send("/verify-email/resend", "email", "Hadi@Example.com").andExpect(status().isAccepted());
        assertNoEmail();

        age("hadi@example.com", EmailPurpose.VERIFY_EMAIL, Duration.ofMinutes(2));
        send("/verify-email/resend", "email", "Hadi@Example.com").andExpect(status().isAccepted());
        String second = emailedToken("VERIFY_EMAIL", "hadi@example.com");

        send("/verify-email", "token", first).andExpect(status().isBadRequest());
        send("/verify-email", "token", second).andExpect(status().isNoContent());
    }

    @Test
    void theResetLinkSetsANewPasswordOnceAndVerifiesTheAddress() throws Exception {
        signUp("indra@example.com", "old-secret").andExpect(status().isCreated());
        String verification = emailedToken("VERIFY_EMAIL", "indra@example.com");
        send("/forgot-password", "email", "indra@example.com").andExpect(status().isAccepted());
        String token = emailedToken("RESET_PASSWORD", "indra@example.com");
        assertThat(tokens.findByTokenHash(token)).as("only a hash is stored").isEmpty();

        resetPassword(token, "short").andExpect(status().isBadRequest());
        resetPassword(verification, "new-secret").andExpect(status().isBadRequest());
        send("/verify-email", "token", token).andExpect(status().isBadRequest());
        resetPassword(token, "new-secret").andExpect(status().isOk())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        passwordSignIn("indra@example.com", "old-secret").andExpect(status().isUnauthorized());
        passwordSignIn("indra@example.com", "new-secret").andExpect(jsonPath("$.emailVerified").value(true));
        resetPassword(token, "other-secret").andExpect(status().isBadRequest());
        send("/verify-email", "token", verification).andExpect(status().isBadRequest());
    }

    @Test
    void anExpiredResetLinkDoesNotWork() throws Exception {
        signUp("joko@example.com", "joko-secret").andExpect(status().isCreated());
        output.clear();
        send("/forgot-password", "email", "joko@example.com");
        String token = emailedToken("RESET_PASSWORD", "joko@example.com");
        age("joko@example.com", EmailPurpose.RESET_PASSWORD, Duration.ofMinutes(61));

        resetPassword(token, "new-secret").andExpect(status().isBadRequest());
        passwordSignIn("joko@example.com", "joko-secret").andExpect(status().isOk());
    }

    @Test
    void aUserWithoutAPasswordCanChooseOneWithAResetLink() throws Exception {
        create("kiki@example.com", "CUSTOMER");
        send("/forgot-password", "email", "kiki@example.com").andExpect(status().isAccepted());

        resetPassword(emailedToken("RESET_PASSWORD", "kiki@example.com"), "kiki-secret").andExpect(status().isOk());

        passwordSignIn("kiki@example.com", "kiki-secret").andExpect(jsonPath("$.emailVerified").value(true));
    }

    @Test
    void anUnknownAddressGetsTheSameAnswerButNoEmail() throws Exception {
        send("/forgot-password", "email", "nobody@example.com").andExpect(status().isAccepted());
        send("/verify-email/resend", "email", "nobody@example.com").andExpect(status().isAccepted());
        assertNoEmail();
    }

    @Test
    void simultaneousRequestsSendOneEmailAndUseALinkOnce() throws Exception {
        create("lina@example.com", "CUSTOMER");
        ExecutorService pool = Executors.newFixedThreadPool(4);
        try {
            Callable<Integer> forgot = () -> send("/forgot-password", "email", "lina@example.com")
                    .andReturn().getResponse().getStatus();
            for (Future<Integer> result : pool.invokeAll(Collections.nCopies(4, forgot))) {
                assertThat(result.get()).isEqualTo(202);
            }
            String token = emailedToken("RESET_PASSWORD", "lina@example.com");
            assertNoEmail();

            Callable<Integer> reset = () -> resetPassword(token, "lina-secret").andReturn().getResponse().getStatus();
            List<Integer> statuses = new ArrayList<>();
            for (Future<Integer> result : pool.invokeAll(Collections.nCopies(4, reset))) {
                statuses.add(result.get());
            }
            assertThat(statuses).containsExactlyInAnyOrder(200, 400, 400, 400);
        } finally {
            pool.shutdownNow();
        }
    }

    private ResultActions send(String path, String field, String value) throws Exception {
        return mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("""
                {"%s":"%s"}""".formatted(field, value)));
    }

    private ResultActions resetPassword(String token, String password) throws Exception {
        return mvc.perform(post("/internal/password-reset").contentType(MediaType.APPLICATION_JSON).content("""
                {"token":"%s","password":"%s"}""".formatted(token, password)));
    }

    /** The token in the next email, which notification-service would send as a link. */
    private String emailedToken(String purpose, String email) {
        Message<byte[]> message = output.receive(1000, "account.email");
        assertThat(message).as("email").isNotNull();
        String event = new String(message.getPayload(), StandardCharsets.UTF_8);
        assertThat(event).contains("\"purpose\":\"" + purpose + "\"").contains("\"email\":\"" + email + "\"");
        return event.replaceAll(".*\"token\":\"([^\"]+)\".*", "$1");
    }

    private void assertNoEmail() {
        assertThat(output.receive(100, "account.email")).isNull();
    }

    /** Makes a link older than it is. */
    private void age(String email, EmailPurpose purpose, Duration by) {
        jdbc.update("UPDATE email_tokens SET issued_at = issued_at - make_interval(secs => ?) WHERE purpose = ?"
                        + " AND user_id = (SELECT id FROM users WHERE email = ?)",
                (double) by.toSeconds(), purpose.name(), email);
    }

    private ResultActions signUp(String email, String password) throws Exception {
        return mvc.perform(post("/sign-up").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","fullName":"Test","password":"%s"}""".formatted(email, password)));
    }

    private ResultActions passwordSignIn(String email, String password) throws Exception {
        return mvc.perform(post("/internal/password-sign-in").contentType(MediaType.APPLICATION_JSON).content("""
                {"email":"%s","password":"%s"}""".formatted(email, password)));
    }

    private ResultActions googleSignIn(String subject, String email) throws Exception {
        return mvc.perform(post("/internal/google-sign-in").contentType(MediaType.APPLICATION_JSON).content("""
                {"subject":"%s","email":"%s","fullName":"Test"}""".formatted(subject, email)));
    }

    @Test
    void anEmailBelongsToOneUserWhateverItsCase() throws Exception {
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content(body("Ana@Example.com", "Another Ana", "CUSTOMER")))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Another user already has the email ana@example.com"));

        mvc.perform(put("/users/3").contentType(MediaType.APPLICATION_JSON)
                        .content(body("ana@example.com", "Bo Hansen", "CUSTOMER")))
                .andExpect(status().isConflict());
        mvc.perform(get("/users/3")).andExpect(jsonPath("$.email").value("bo@example.com"));
    }

    @Test
    void keepsTheOnlyActiveAdmin() throws Exception {
        mvc.perform(post("/users/1/deactivate"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.error").value("Shop Admin is the only active admin"));
        mvc.perform(put("/users/1").contentType(MediaType.APPLICATION_JSON)
                        .content(body("admin@example.com", "Shop Admin", "CUSTOMER")))
                .andExpect(status().isConflict());
        mvc.perform(get("/users/1"))
                .andExpect(jsonPath("$.role").value("ADMIN"))
                .andExpect(jsonPath("$.status").value("ACTIVE"));
    }

    @Test
    void simultaneousRequestsCannotRemoveTheLastTwoAdmins() throws Exception {
        long second = create("second.admin@example.com", "ADMIN");
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            for (int round = 0; round < 20; round++) {
                List<Future<Integer>> results = pool.invokeAll(List.of(
                        () -> statusOf(post("/users/1/deactivate")),
                        () -> statusOf(post("/users/{id}/deactivate", second))));
                assertThat(List.of(results.get(0).get(), results.get(1).get())).containsExactlyInAnyOrder(200, 409);
                users.findAllById(List.of(1L, second)).forEach(user -> {
                    user.activate();
                    users.save(user);
                });
            }
        } finally {
            pool.shutdownNow();
            mvc.perform(post("/users/{id}/deactivate", second));
        }
    }

    @Test
    void unknownUserIs404() throws Exception {
        mvc.perform(get("/users/9999")).andExpect(status().isNotFound());
        mvc.perform(post("/users/9999/deactivate")).andExpect(status().isNotFound());
        mvc.perform(put("/users/9999").contentType(MediaType.APPLICATION_JSON)
                        .content(body("nobody@example.com", "Nobody", "CUSTOMER")))
                .andExpect(status().isNotFound());
    }

    @Test
    void rejectsInvalidUsers() throws Exception {
        for (String invalid : List.of(
                body("not-an-email", "Cara", "CUSTOMER"),
                body("cara2@example.com", " ", "CUSTOMER"),
                body("cara2@example.com", "Cara", "OWNER"),
                "{\"email\":\"cara2@example.com\",\"fullName\":\"Cara\"}")) {
            mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(invalid))
                    .andExpect(status().isBadRequest());
        }
    }

    @Test
    void servesApiDocsAndSwaggerUi() throws Exception {
        mvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.info.title").value("User Service"))
                .andExpect(jsonPath("$.servers[0].url").value("http://localhost"))
                .andExpect(jsonPath("$.paths['/users/{id}'].put.summary").exists());
        mvc.perform(get("/swagger-ui/index.html")).andExpect(status().isOk());
    }

    @Test
    void apiDocsUseTheGatewayPrefixWhenForwarded() throws Exception {
        mvc.perform(get("/v3/api-docs").header("X-Api-Prefix", "/api"))
                .andExpect(jsonPath("$.servers[0].url").value("/api"));
    }

    private long create(String email, String role) throws Exception {
        String created = mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON)
                        .content(body(email, "Test User", role)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andReturn().getResponse().getContentAsString();
        return Long.parseLong(created.replaceAll(".*\"id\":(\\d+).*", "$1"));
    }

    private int statusOf(MockHttpServletRequestBuilder request) throws Exception {
        return mvc.perform(request).andReturn().getResponse().getStatus();
    }

    private static String body(String email, String fullName, String role) {
        return """
                {"email":"%s","fullName":"%s","role":"%s"}""".formatted(email, fullName, role);
    }
}
