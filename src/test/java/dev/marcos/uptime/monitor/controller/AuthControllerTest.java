package dev.marcos.uptime.monitor.controller;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import dev.marcos.uptime.monitor.config.TokenService;
import dev.marcos.uptime.monitor.configuration.AbstractIntegrationTest;

import dev.marcos.uptime.monitor.dto.request.LoginRequest;
import dev.marcos.uptime.monitor.dto.request.RegisterRequest;
import dev.marcos.uptime.monitor.model.Role;
import dev.marcos.uptime.monitor.model.User;
import dev.marcos.uptime.monitor.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;


import java.util.UUID;
import java.util.stream.Stream;

import static org.assertj.core.api.AssertionsForClassTypes.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import static org.assertj.core.api.Assertions.assertThat;
@AutoConfigureMockMvc
public class AuthControllerTest extends AbstractIntegrationTest {

    @Autowired
    private  UserRepository userRepository;
    @Autowired
    private PasswordEncoder passwordEncoder;
    private final ObjectMapper objectMapper = new ObjectMapper();
    @Autowired
    private MockMvc mockMvc;
    @Autowired
    TokenService tokenService;
    @BeforeEach
    void setUp() {
        userRepository.deleteAll();
    }
    private void registerUser(RegisterRequest request) throws Exception {
         mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.token").isNotEmpty());
    }

    @Test
    void shouldRegisterSuccessfully() throws Exception {
        RegisterRequest request = new RegisterRequest("User","123");
        registerUser(request);

        User user = userRepository.findByUsername(request.username()).orElseThrow();

        assertThat(userRepository.findAll()).hasSize(1);
        assertThat(passwordEncoder.matches(request.password(),user.getPassword())).isTrue();
        assertThat(user.getId()).isNotNull();
        assertThat(user.getRole()).isEqualTo(Role.USER);
    }
    @Test
    void shouldNotRegisterAlreadyExistingUser() throws Exception {
        RegisterRequest primaryUser = new RegisterRequest("a nice dude","123");
        RegisterRequest secondUser = new RegisterRequest("a nice dude","AnotherPassword");

        registerUser(primaryUser);
        UUID idBefore = userRepository.findByUsername(primaryUser.username()).orElseThrow().getId();

        mockMvc.perform(post("/auth/register")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(secondUser)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.message").isNotEmpty());

        User after = userRepository.findByUsername(primaryUser.username()).orElseThrow();


        assertThat(userRepository.findAll()).hasSize(1);
        assertThat(idBefore).isEqualTo(after.getId());
        assertThat(passwordEncoder.matches(primaryUser.password(),after.getPassword())).isTrue();
    }
    @Test
    void databaseShouldRejectDuplicateUsername() {
        userRepository.saveAndFlush(new User("dup", "hash1", Role.USER));

        assertThatThrownBy(() ->
                userRepository.saveAndFlush(new User("dup", "hash2", Role.USER)))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
    @ParameterizedTest
    @MethodSource("invalidRequests")
    void shouldRejectInvalidRegister(RegisterRequest request) throws Exception {
        mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());

        assertThat(userRepository.findAll()).isEmpty();
    }

    static Stream<RegisterRequest> invalidRequests() {
        return Stream.of(
                new RegisterRequest("", "123"),
                new RegisterRequest("   ", "123"),
                new RegisterRequest(null, "123"),
                new RegisterRequest("user", ""),
                new RegisterRequest("user", null)
        );
    }
    @Test
    void shouldLoginSuccessfully() throws Exception {
        RegisterRequest registerRequest = new RegisterRequest("roberto","1234");
        registerUser(registerRequest);

        String token = mockMvc.perform(post("/auth/login")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new LoginRequest(registerRequest.username(),registerRequest.password()))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andReturn().getResponse().getContentAsString();

        token = objectMapper.readTree(token).get("token").asText();

        assertThat(tokenService.validateToken(token)).isEqualTo(registerRequest.username());

    }
}
