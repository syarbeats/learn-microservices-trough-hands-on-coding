package com.example.shop.user;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.greaterThan;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import com.example.shop.user.repository.UserRepository;

/** Full application against a real Postgres started by Testcontainers (needs Docker). */
@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
@Testcontainers
class UserServiceIntegrationTest {

    @Container
    @ServiceConnection
    static PostgreSQLContainer postgres = new PostgreSQLContainer("postgres:17");

    @Autowired
    MockMvc mvc;
    @Autowired
    UserRepository users;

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

    private org.springframework.test.web.servlet.ResultActions googleSignIn(String subject, String email) throws Exception {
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
