package com.dev.expense.tracker;

import com.dev.expense.tracker.model.*;
import com.dev.expense.tracker.repository.*;
import com.dev.expense.tracker.security.JwtService;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.Filter;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.context.WebApplicationContext;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import org.springframework.beans.factory.annotation.Value;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.*;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT, properties = {
        "server.address=127.0.0.1",
        "spring.autoconfigure.exclude=org.springframework.boot.jdbc.autoconfigure.DataSourceAutoConfiguration",
        "logging.level.org.springframework.boot.security=ERROR"
})
class ExpenseTrackerApplicationTests {
    private static final String KEY = UUID.randomUUID().toString();
    private static final String EMAIL = "one@example.test";
    private static final String EXPENSE = """
            {"title":"Lunch","amount":"12.50","category":"Food","expenseDate":"2026-01-01"}
            """;

    @DynamicPropertySource
    static void testProperties(DynamicPropertyRegistry registry) {
        registry.add("jwt.secret", () -> KEY);
    }

    @MockitoBean UserRepository users;
    @MockitoBean ExpenseRepository expenses;
    @MockitoBean BudgetRepository budgets;
    @Autowired JwtService jwt;
    @Autowired BCryptPasswordEncoder encoder;

    private MockMvc mvc;
    private String bearer;
    private User owner;

    @BeforeEach
    void setup(@Autowired WebApplicationContext context) {
        mvc = MockMvcBuilders.webAppContextSetup(context)
                .addFilters(context.getBean("springSecurityFilterChain", Filter.class)).build();
        owner = new User();
        owner.setId(1L);
        owner.setEmail(EMAIL);
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(owner));
        bearer = "Bearer " + jwt.generateToken(EMAIL);
    }

    private MockHttpServletRequestBuilder authenticated(MockHttpServletRequestBuilder request) {
        return request.header("Authorization", bearer).contentType(MediaType.APPLICATION_JSON);
    }

    @Test
    void contextLoads(@Autowired WebApplicationContext context) {
        // The default application must not initialize any Gemini clients.
        assertEquals(0, context.getBeansOfType(com.google.genai.Client.class).size());
        assertEquals(0, context.getBeansOfType(org.springframework.ai.chat.client.ChatClient.class).size());
    }

    @Test
    void registrationAndLoginRemainPublic() throws Exception {
        String body = """
                {"name":"Test","email":"new@example.test","password":"sample-pass"}
                """;
        when(users.save(any(User.class))).thenAnswer(call -> call.getArgument(0));
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isCreated()).andExpect(jsonPath("$.password").doesNotExist());
        owner.setPassword(encoder.encode("sample-pass"));
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON)
                .content(body.replace("new@example.test", EMAIL)))
                .andExpect(status().isOk()).andExpect(jsonPath("$.token").isNotEmpty());
        mvc.perform(post("/auth/login").contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void userDirectoryIsPrivate() throws Exception {
        mvc.perform(get("/users")).andExpect(status().isUnauthorized());
        mvc.perform(authenticated(get("/users"))).andExpect(status().isForbidden());
        mvc.perform(get("/v3/api-docs")).andExpect(status().isUnauthorized());
        verify(users, never()).findAll();
    }

    @Test
    void missingMalformedExpiredAndIncorrectlySignedTokensAreRejected() throws Exception {
        String expired = Jwts.builder().subject(EMAIL).expiration(new Date(0))
                .signWith(Keys.hmacShaKeyFor(KEY.getBytes(StandardCharsets.UTF_8))).compact();
        String noExpiry = Jwts.builder().subject(EMAIL)
                .signWith(Keys.hmacShaKeyFor(KEY.getBytes(StandardCharsets.UTF_8))).compact();
        String noSubject = Jwts.builder().expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Keys.hmacShaKeyFor(KEY.getBytes(StandardCharsets.UTF_8))).compact();
        String other = Jwts.builder().subject(EMAIL).expiration(new Date(System.currentTimeMillis() + 60000))
                .signWith(Jwts.SIG.HS256.key().build()).compact();
        mvc.perform(get("/expenses")).andExpect(status().isUnauthorized());
        for (String token : List.of("malformed", expired, noExpiry, noSubject, other)) {
            mvc.perform(get("/expenses").header("Authorization", "Bearer " + token))
                    .andExpect(status().isUnauthorized());
        }
        verifyNoInteractions(expenses);
    }

    @Test
    void readsAreScopedToTheSignedInAccount() throws Exception {
        for (long id : List.of(1L, 2L)) {
            User user = new User();
            user.setId(id);
            user.setEmail("user" + id + "@example.test");
            when(users.findByEmail(user.getEmail())).thenReturn(Optional.of(user));
            bearer = "Bearer " + jwt.generateToken(user.getEmail());
            when(expenses.findByUserId(eq(id), any(Pageable.class))).thenReturn(Page.empty());
            mvc.perform(authenticated(get("/expenses"))).andExpect(status().isOk());
            mvc.perform(authenticated(get("/expenses/category/Food"))).andExpect(status().isOk());
            mvc.perform(authenticated(get("/expenses/search/Lunch"))).andExpect(status().isOk());
            verify(expenses).findByUserId(eq(id), any(Pageable.class));
            verify(expenses).findByUserIdAndCategory(id, "Food");
            verify(expenses).findByUserIdAndTitleContainingIgnoreCase(id, "Lunch");
        }
        verifyNoMoreInteractions(expenses);
    }

    @Test
    void anotherUsersExpenseCannotBeChanged() throws Exception {
        User other = new User();
        other.setEmail("two@example.test");
        Expense expense = new Expense();
        expense.setUser(other);
        when(expenses.findById(2L)).thenReturn(Optional.of(expense));
        mvc.perform(authenticated(put("/expenses/2")).content(EXPENSE)).andExpect(status().isForbidden());
        mvc.perform(authenticated(delete("/expenses/2"))).andExpect(status().isForbidden());
        verify(expenses, never()).save(any());
        verify(expenses, never()).delete(any());
    }

    @Test
    void validExpenseAndBudgetUseAuthenticatedOwner() throws Exception {
        when(expenses.save(any())).thenAnswer(call -> call.getArgument(0));
        when(budgets.save(any())).thenAnswer(call -> call.getArgument(0));
        mvc.perform(authenticated(post("/expenses")).content(EXPENSE)).andExpect(status().isCreated());
        mvc.perform(authenticated(post("/budget")).content("""
                {"month":"1","year":"2026","amount":"200.50"}
                """)).andExpect(status().isOk());
        verify(expenses).save(argThat(expense -> expense.getUser() == owner));
        verify(budgets).save(argThat(budget -> budget.getUser() == owner));
    }

    @Test
    void invalidFinancialInputsAreRejectedBeforePersistence() throws Exception {
        for (String amount : List.of("0", "-1", "1.234", "NaN", "Infinity")) {
            mvc.perform(authenticated(post("/expenses")).content(EXPENSE.replace("12.50", amount)))
                    .andExpect(status().isBadRequest());
        }
        mvc.perform(authenticated(post("/budget")).content("""
                {"month":13,"year":2026,"amount":100}
                """)).andExpect(status().isBadRequest());
        mvc.perform(authenticated(put("/budget?month=1&year=2026")).content("{\"amount\":-1}"))
                .andExpect(status().isBadRequest());
        mvc.perform(authenticated(get("/budget/status?month=0&year=2026"))).andExpect(status().isBadRequest());
        for (String query : List.of("page=-1", "size=101", "sortBy=user", "direction=invalid")) {
            mvc.perform(authenticated(get("/expenses?" + query))).andExpect(status().isBadRequest());
        }
        mvc.perform(authenticated(get("/expenses/filter?startDate=02-01-2026&endDate=01-01-2026")))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(expenses, budgets);
    }

    @Value("${local.server.port}")
    private int port;

    @Test
    void servletErrorDispatchPreservesStatusAndSession() throws Exception {
        // MockMvc alone does not run the container's ERROR dispatch.
        HttpClient client = HttpClient.newHttpClient();
        when(expenses.findByUserId(eq(1L), any(Pageable.class))).thenReturn(Page.empty());
        for (String path : List.of("/expenses?size=101", "/expenses?sortBy=unknown",
                "/expenses/filter?startDate=02-01-2026&endDate=01-01-2026",
                "/budget/status?month=13&year=2026")) {
            assertEquals(400, send(client, path, null), path);
        }
        assertEquals(400, send(client, "/budget?month=1&year=2026", "{\"amount\":-1}"));
        assertEquals(403, send(client, "/users", null));
        assertEquals(200, send(client, "/expenses?size=5", null));
    }

    private int send(HttpClient client, String path, String update) throws Exception {
        var request = HttpRequest.newBuilder(URI.create("http://127.0.0.1:" + port + path))
                .header("Authorization", bearer);
        if (update != null) {
            request.header("Content-Type", "application/json").PUT(HttpRequest.BodyPublishers.ofString(update));
        }
        return client.send(request.build(), HttpResponse.BodyHandlers.discarding()).statusCode();
    }

    @Test
    void fractionalBudgetPeriodsCannotBeTruncated() throws Exception {
        for (String period : List.of("2.9,2026", "2,2026.7", "\"2.9\",2026", "1,\"2026.7\"")) {
            String[] fields = period.split(",");
            mvc.perform(authenticated(post("/budget")).content(
                    "{\"month\":" + fields[0] + ",\"year\":" + fields[1] + ",\"amount\":40}"))
                    .andExpect(status().isBadRequest());
        }
        verifyNoInteractions(budgets);
    }

    @Test
    void unsafeAmountsAreRejectedBeforeRounding() throws Exception {
        for (String amount : List.of("10000000000000000.01", "0.0099999999999999999",
                "1.00000000000000001", "10000000000000", "1e-3", "1e309")) {
            for (String value : List.of(amount, "\"" + amount + "\"")) {
                mvc.perform(authenticated(post("/expenses")).content(EXPENSE.replace("\"12.50\"", value)))
                        .andExpect(status().isBadRequest());
                mvc.perform(authenticated(put("/budget?month=1&year=2026")).content("{\"amount\":" + value + "}"))
                        .andExpect(status().isBadRequest());
            }
        }
        verifyNoInteractions(expenses, budgets);
    }

    @Test
    void validAmountBoundariesRemainUsable() throws Exception {
        when(expenses.save(any())).thenAnswer(call -> call.getArgument(0));
        for (String amount : List.of("0.01", "12.50", "9999999999999.99")) {
            mvc.perform(authenticated(post("/expenses")).content(EXPENSE.replace("\"12.50\"", amount)))
                    .andExpect(status().isCreated())
                    .andExpect(jsonPath("$.amount").value(Double.parseDouble(amount)));
        }
    }

    @Test
    void duplicatesAreConflictsAndBudgetChangesAreOwnerScoped() throws Exception {
        mvc.perform(post("/users").contentType(MediaType.APPLICATION_JSON).content("""
                {"name":"Duplicate","email":"one@example.test","password":"sample-pass"}
                """)).andExpect(status().isConflict());
        Budget existing = new Budget();
        existing.setUser(owner);
        existing.setMonth(1);
        existing.setYear(2026);
        when(budgets.findByUserIdAndMonthAndYear(1L, 1, 2026)).thenReturn(Optional.of(existing));
        when(budgets.save(existing)).thenReturn(existing);
        mvc.perform(authenticated(post("/budget")).content("""
                {"month":1,"year":2026,"amount":100}
                """)).andExpect(status().isConflict());
        mvc.perform(authenticated(put("/budget?month=1&year=2026")).content("{\"amount\":\"125.99\"}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.amount").value(125.99));
        mvc.perform(authenticated(delete("/budget?month=1&year=2026"))).andExpect(status().isOk());
        verify(budgets).delete(existing);
        verify(budgets).save(existing);
    }

    @Test
    void extractionRequiresLoginAndFallsBackWithoutAi() throws Exception {
        String path = "/expenses/ai/extract";
        String body = "{\"text\":\"Spent 50 on tea today\"}";
        mvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content(body))
                .andExpect(status().isUnauthorized());
        mvc.perform(authenticated(post(path)).content(body))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.message").value("AI disabled. Enter the expense manually."));
        mvc.perform(authenticated(post(path)).content("{\"text\":\" \"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(authenticated(post(path)).content("{\"text\":\"" + "x".repeat(501) + "\"}"))
                .andExpect(status().isBadRequest());
        mvc.perform(authenticated(post(path)).content("{bad-sensitive-input"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.message").value("Provide one expense in 1 to 500 characters."));
        verifyNoInteractions(expenses, budgets);
    }
}
