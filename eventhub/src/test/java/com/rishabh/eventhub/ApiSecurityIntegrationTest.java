package com.rishabh.eventhub;

import java.util.List;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.request.MockMvcRequestBuilders;

import java.time.LocalDateTime;
import java.util.UUID;

import static org.springframework.http.HttpMethod.DELETE;
import static org.springframework.http.HttpMethod.GET;
import static org.springframework.http.HttpMethod.PATCH;
import static org.springframework.http.HttpMethod.POST;
import static org.springframework.http.HttpMethod.PUT;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class ApiSecurityIntegrationTest {

    private static final String ADMIN_EMAIL = "admin@eventhub.com";
    private static final String ADMIN_PASSWORD = "Admin@12345";   // dev default from application.properties
    private static final String PASSWORD = "password123";

    @Autowired private MockMvc mockMvc;

    // ---------- helpers ----------

    private ResultActions call(HttpMethod method, String url, String token, String body) throws Exception {
        MockHttpServletRequestBuilder request = MockMvcRequestBuilders.request(method, url);
        if (body != null) {
            request.contentType(MediaType.APPLICATION_JSON).content(body);
        }
        if (token != null) {
            request.header("Authorization", "Bearer " + token);
        }
        return mockMvc.perform(request);
    }

    private String responseBody(ResultActions result) throws Exception {
        return result.andReturn().getResponse().getContentAsString();
    }

    private String uniqueEmail() {
        return UUID.randomUUID() + "@example.com";
    }

    private String loginToken(String email, String password) throws Exception {
        String json = "{\"email\":\"" + email + "\",\"password\":\"" + password + "\"}";
        String body = responseBody(call(POST, "/api/auth/login", null, json)
                .andExpect(status().isOk()));
        return JsonPath.read(body, "$.token");
    }

    private long register(String email) throws Exception {
        String json = "{\"name\":\"Test\",\"email\":\"" + email
                + "\",\"password\":\"" + PASSWORD + "\"}";
        String body = responseBody(call(POST, "/api/auth/register", null, json)
                .andExpect(status().isCreated()));
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String adminToken() throws Exception {
        return loginToken(ADMIN_EMAIL, ADMIN_PASSWORD);
    }

    private String newUserToken() throws Exception {
        String email = uniqueEmail();
        register(email);
        return loginToken(email, PASSWORD);
    }

    private String newOrganizerToken() throws Exception {
        String email = uniqueEmail();
        long id = register(email);
        call(PATCH, "/api/admin/users/" + id + "/role", adminToken(), "{\"role\":\"ORGANIZER\"}")
                .andExpect(status().isOk());
        return loginToken(email, PASSWORD);
    }

    private String eventJson(int capacity) {
        return "{\"title\":\"Tech Meetup\",\"description\":\"desc\",\"venue\":\"Indore Hub\","
                + "\"startTime\":\"" + LocalDateTime.now().plusDays(10).withNano(0)
                + "\",\"capacity\":" + capacity + ",\"price\":199.99}";
    }

    private long createEvent(String token, int capacity) throws Exception {
        String body = responseBody(call(POST, "/api/events", token, eventJson(capacity))
                .andExpect(status().isCreated()));
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }

    private String bookingJson(long eventId, int seats) {
        return "{\"eventId\":" + eventId + ",\"seats\":" + seats + "}";
    }

    // ---------- authentication ----------

    @Test
    void register_withInvalidData_returns400WithFieldErrors() throws Exception {
        call(POST, "/api/auth/register", null,
                "{\"name\":\"Test\",\"email\":\"not-an-email\",\"password\":\"123\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.email").exists())
                .andExpect(jsonPath("$.password").exists());
    }

    @Test
    void register_duplicateEmail_returns409() throws Exception {
        String email = uniqueEmail();
        register(email);

        call(POST, "/api/auth/register", null,
                "{\"name\":\"Test\",\"email\":\"" + email + "\",\"password\":\"" + PASSWORD + "\"}")
                .andExpect(status().isConflict());
    }

    @Test
    void login_withWrongPassword_returns401() throws Exception {
        String email = uniqueEmail();
        register(email);

        call(POST, "/api/auth/login", null,
                "{\"email\":\"" + email + "\",\"password\":\"wrong-password\"}")
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error").value("Invalid email or password"));
    }

    @Test
    void protectedEndpoint_withGarbageToken_returns401() throws Exception {
        call(GET, "/api/bookings/my", "not.a.real.token", null)
                .andExpect(status().isUnauthorized());
    }

    // ---------- authorization ----------

    @Test
    void listEvents_isPublic() throws Exception {
        call(GET, "/api/events", null, null)
                .andExpect(status().isOk());
    }

    @Test
    void createEvent_withoutToken_returns401() throws Exception {
        call(POST, "/api/events", null, eventJson(5))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void createEvent_asNormalUser_returns403() throws Exception {
        call(POST, "/api/events", newUserToken(), eventJson(5))
                .andExpect(status().isForbidden());
    }

    @Test
    void createEvent_asOrganizer_returns201WithOwner() throws Exception {
        call(POST, "/api/events", newOrganizerToken(), eventJson(5))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.availableSeats").value(5))
                .andExpect(jsonPath("$.organizerId").isNumber());
    }

    @Test
    void createEvent_withPastDate_returns400() throws Exception {
        String pastEvent = "{\"title\":\"Old\",\"venue\":\"Hall\",\"startTime\":\"2020-01-01T10:00:00\","
                + "\"capacity\":5,\"price\":10}";

        call(POST, "/api/events", newOrganizerToken(), pastEvent)
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.startTime").exists());
    }

    @Test
    void adminEndpoints_areRestrictedToAdmins() throws Exception {
        call(GET, "/api/admin/users", null, null).andExpect(status().isUnauthorized());
        call(GET, "/api/admin/users", newUserToken(), null).andExpect(status().isForbidden());
        call(GET, "/api/admin/users", adminToken(), null).andExpect(status().isOk());
    }

    @Test
    void admin_cannotChangeOwnRole() throws Exception {
        String body = responseBody(call(GET, "/api/admin/users?size=50", adminToken(), null)
                .andExpect(status().isOk()));
        List<Integer> ids = JsonPath.read(body, "$.content[?(@.email=='" + ADMIN_EMAIL + "')].id");
        Integer adminId = ids.get(0);
        call(PATCH, "/api/admin/users/" + adminId + "/role", adminToken(), "{\"role\":\"USER\"}")
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("You cannot change your own role"));
    }

    // ---------- event ownership ----------

    @Test
    void organizer_canOnlyEditOwnEvents() throws Exception {
        String owner = newOrganizerToken();
        String other = newOrganizerToken();
        long eventId = createEvent(owner, 5);

        call(PUT, "/api/events/" + eventId, other, eventJson(8)).andExpect(status().isForbidden());
        call(DELETE, "/api/events/" + eventId, other, null).andExpect(status().isForbidden());
        call(PUT, "/api/events/" + eventId, owner, eventJson(8)).andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(8));
        call(PUT, "/api/events/" + eventId, adminToken(), eventJson(9)).andExpect(status().isOk())
                .andExpect(jsonPath("$.capacity").value(9));
    }

    @Test
    void getUnknownEvent_returns404() throws Exception {
        call(GET, "/api/events/999999", null, null)
                .andExpect(status().isNotFound());
    }

    // ---------- bookings ----------

    @Test
    void bookingFlow_updatesSeats_blocksOverbooking_andHidesOtherUsersBookings() throws Exception {
        long eventId = createEvent(newOrganizerToken(), 5);
        String alice = newUserToken();
        String bob = newUserToken();

        String created = responseBody(call(POST, "/api/bookings", alice, bookingJson(eventId, 2))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.status").value("CONFIRMED")));
        long bookingId = ((Number) JsonPath.read(created, "$.id")).longValue();

        call(GET, "/api/events/" + eventId, null, null)
                .andExpect(jsonPath("$.availableSeats").value(3));

        call(POST, "/api/bookings", bob, bookingJson(eventId, 4))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error").value("Only 3 seats left"));

        call(DELETE, "/api/bookings/" + bookingId, bob, null)
                .andExpect(status().isNotFound());

        call(DELETE, "/api/bookings/" + bookingId, alice, null)
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("CANCELLED"));

        call(GET, "/api/events/" + eventId, null, null)
                .andExpect(jsonPath("$.availableSeats").value(5));

        call(DELETE, "/api/bookings/" + bookingId, alice, null)
                .andExpect(status().isBadRequest());
    }

    @Test
    void booking_withoutToken_returns401() throws Exception {
        call(POST, "/api/bookings", null, bookingJson(1, 1))
                .andExpect(status().isUnauthorized());
    }
}