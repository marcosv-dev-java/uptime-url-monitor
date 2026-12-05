package dev.marcos.uptime.monitor.controller;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.fasterxml.jackson.databind.ObjectMapper;
import dev.marcos.uptime.monitor.configuration.AbstractIntegrationTest;
import dev.marcos.uptime.monitor.dto.request.MonitorRequest;
import dev.marcos.uptime.monitor.dto.request.MonitorUpdateRequest;
import dev.marcos.uptime.monitor.dto.request.PauseRequest;
import dev.marcos.uptime.monitor.dto.request.RegisterRequest;
import dev.marcos.uptime.monitor.model.TimeUnit;
import dev.marcos.uptime.monitor.repository.MonitorRepository;
import dev.marcos.uptime.monitor.repository.UserRepository;
import org.junit.jupiter.api.Assertions;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.http.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;

import java.time.Instant;


@AutoConfigureMockMvc
public class MonitorControllerTest extends AbstractIntegrationTest {

    @Autowired
    private MockMvc mockMvc;
    @Autowired
    private MonitorRepository monitorRepository;
    @Autowired
    private UserRepository userRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();

    private String tokenUser1;

    @BeforeEach
    void setup() throws Exception {
        monitorRepository.deleteAll();
        userRepository.deleteAll();
        tokenUser1 = registerAndLogin("user1", "password123");

    }
    private Long createMonitor(String userToken, MonitorRequest request) throws Exception {
        var result = mockMvc.perform(post("/monitors")
                        .header("Authorization", "Bearer " + userToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isCreated())
                .andReturn();

        var response = objectMapper.readTree(result.getResponse().getContentAsString());
        return response.get("id").asLong();
    }
    private void deactivateMonitor(String userToken, Long id) throws Exception {
        mockMvc.perform(delete("/monitors/" + id))
                .andExpect(status().isOk());
    }
    private void assertForbidden(MockHttpServletRequestBuilder request) throws Exception {
        String tokenUser2 = this.registerAndLogin("User2", "1234");
        mockMvc.perform(request.header("Authorization", "Bearer " + tokenUser2))
                .andExpect(status().isForbidden());
    }

    private String registerAndLogin(String username, String password) throws Exception {
        var result = mockMvc.perform(post("/auth/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(
                                new RegisterRequest(username, password))))
                .andExpect(status().isCreated())
                .andReturn();
        var response = objectMapper.readTree(result.getResponse().getContentAsString());
        return response.get("token").asText();
    }

    @Test
    void shouldReturnOnlyMonitorsOfAuthenticatedUser() throws Exception {
        // create user 1 monitor
        MonitorRequest  request = new MonitorRequest("Monitor User1", "https://google.com", 300);
        createMonitor(tokenUser1, request);

        // create user 2 monitor
         String tokenUser2 = this.registerAndLogin("user2", "password123");
        createMonitor(tokenUser2, new MonitorRequest("Monitor User2", "https://github.com", 300));

        // user1 only can see your own monitor
        mockMvc.perform(get("/monitors")
                        .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].name").value("Monitor User1"));
    }
    @Test
    void shouldDenyIdorOnGetMonitorById() throws Exception {
        Long id1 = createMonitor(tokenUser1, new MonitorRequest("Monitor User1", "https://google.com", 300));
        createMonitor(tokenUser1, new MonitorRequest("Monitor2 User1", "https://google.com", 100));
        String tokenUser2 = this.registerAndLogin("user2","1234");
        mockMvc.perform(get("/monitors/" + id1)
                .header("Authorization", "Bearer " + tokenUser2))
                .andExpect(status().isForbidden());
    }
    @Test
    void shouldReturnMonitorById() throws Exception {
        Long idMonitor = createMonitor(tokenUser1, new MonitorRequest("monitor","https://google.com",100));
        mockMvc.perform(get("/monitors/" + idMonitor)
                .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(idMonitor));
    }
    @Test
    void shouldRejectInvalidToken() throws Exception {
        mockMvc.perform(get("/monitors")
                .header("Authorization", "Bearer invalidToken"))
                .andExpect(status().isForbidden());
    }
    @Test
    void shouldCreateMonitor() throws Exception {
        mockMvc.perform(post("/monitors")
                        .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new MonitorRequest("MyName","https://google.com",10))))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.name").value("MyName"))
                .andExpect(jsonPath("$.status").value("UNKNOWN"));

    }
    @Test
    void shouldRejectTokenOfDeletedUser() throws Exception {
        userRepository.deleteAll();
        mockMvc.perform(get("/monitors")
                .header("Authorization", "Bearer " + tokenUser1))
            .andExpect(status().isForbidden());
    }
    @Test
    void shouldDenyIdorOnPutMonitorById() throws Exception {
        Long idMonitorUser1 = this.createMonitor(tokenUser1,new MonitorRequest("Name","https://google.com",22));
        MonitorUpdateRequest updateRequest = new MonitorUpdateRequest("","",22);
        this.assertForbidden(put("/monitors/" + idMonitorUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateRequest)));
    }
    @Test
    void shouldDenyIdorOnDeleteMonitorById() throws Exception {
        Long monitorUser1 = this.createMonitor(tokenUser1,new MonitorRequest("name","https://google.com", 22));
        assertForbidden(delete("/monitors/" + monitorUser1));
    }
    @Test
    void shouldDenyIdorOnPauseMonitorById() throws Exception {
        Long monitorUser1 = this.createMonitor(tokenUser1,new MonitorRequest("name","https://google.com", 22));
        assertForbidden(put("/monitors/" + monitorUser1+"/pause")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new PauseRequest(TimeUnit.DAY,20))));
    }
    @Test
    void shouldDenyIdorOnUnpauseMonitorById() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("name", "https://google.com", 22));
        assertForbidden(put("/monitors/" + id + "/unpause"));
    }
    @Test
    void shouldUpdateMonitor() throws Exception {
        MonitorUpdateRequest updateRequest = new MonitorUpdateRequest("Name Updated","https://google.com",22);
        Long monitorId = createMonitor(tokenUser1,new MonitorRequest("Name","https://google.com", 30));
        mockMvc.perform(put("/monitors/" + monitorId)
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value(updateRequest.name()));
    }
    @ParameterizedTest
    @CsvSource({"'',''", "'  ','  '"})
    void shouldIgnoreBlankFieldsAndInvalidInterval(String name, String url) throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("name", "https://google.com", 300));
        mockMvc.perform(put("/monitors/" + id)
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new MonitorUpdateRequest(name, url, -5))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("name"))
                .andExpect(jsonPath("$.url").value("https://google.com"));
        var monitor = monitorRepository.findById(id).orElseThrow();
        assertEquals(300, monitor.getIntervalSeconds());

    }
    @Test
    void shouldOnlyUpdateMonitorName() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name","https://google.com",20));
        MonitorUpdateRequest updateRequest = new MonitorUpdateRequest("A nice new name",null,null);
        mockMvc.perform(put("/monitors/" + id)
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.name").value("A nice new name"))
                .andExpect(jsonPath("$.url").value("https://google.com"));
        assertEquals(20, monitorRepository.findById(id).orElseThrow().getIntervalSeconds());

    }
    private void deactivateMonitor(Long id) throws Exception {
        mockMvc.perform(delete("/monitors/" + id)
                        .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isOk());
    }
    @Test
    void shouldNotUpdateInactiveMonitor() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name","https://google.com",20));
        deactivateMonitor(id);
        MonitorUpdateRequest updateRequest = new MonitorUpdateRequest("A nice new name",null,null);
        mockMvc.perform(put("/monitors/" + id)
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isBadRequest());
    }
    @Test
    void shouldUpdateEverythingInMonitor()throws Exception{
        Long id = createMonitor(tokenUser1, new MonitorRequest("Before Name","https://google.com",67));
        MonitorUpdateRequest updateRequest = new MonitorUpdateRequest("ein neuer Name","https://github.com",60);
        mockMvc.perform(put("/monitors/" + id)
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(updateRequest)))
                .andExpect(status().isOk());
        var monitor = monitorRepository.findById(id).orElseThrow();
        assertEquals("ein neuer Name", monitor.getName());
        assertEquals("https://github.com", monitor.getUrl());
        assertEquals(60, monitor.getIntervalSeconds());
    }
    @Test
    void shouldDenyIdorOnUnPauseMonitorById() throws Exception {
        Long id = createMonitor(tokenUser1,new MonitorRequest("Name", "https://github.com",10));
        this.assertForbidden(put("/monitors/" + id  + "/unpause"));
    }
    @Test
    void shouldSoftDeleteMonitor() throws Exception {
        Long id = createMonitor(tokenUser1,new MonitorRequest("Name", "https://github.com",10));
        mockMvc.perform(delete("/monitors/" + id)
                .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isOk());
        Assertions.assertEquals(false, monitorRepository.findById(id).orElseThrow().getActive());
    }
    @Test
    void shouldNotFoundANonExistenceId_DELETE() throws Exception {
        mockMvc.perform(delete("/monitors/" + 5)
                .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isNotFound());
    }
    @Test
    void shouldPauseMonitorSuccessfully() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name", "https://github.com",10));
        PauseRequest pauseRequest = new PauseRequest(TimeUnit.HOUR, 30);
        mockMvc.perform(put("/monitors/" + id + "/pause")
                .header("Authorization", "Bearer " + tokenUser1)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(pauseRequest)))
    .andExpect(status().isNoContent());
        assertTrue(monitorRepository.findById(id).orElseThrow().getPausedUntil().isAfter(Instant.now()));

    }
    @Test
    void shouldThrowBadRequestWithInvalidBody_PAUSE() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name", "https://github.com",10));
        PauseRequest request =  new PauseRequest(null, null);
        mockMvc.perform(put("/monitors/" + id + "/pause")
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
    @Test
    void shouldDoesNotPauseAInactiveMonitor() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name", "https://github.com",10));
        mockMvc.perform(delete("/monitors/" + id)
                .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isOk());
        var monitor = monitorRepository.findById(id).orElseThrow();
        Assertions.assertFalse(monitor.getActive());
        PauseRequest pauseRequest = new PauseRequest(TimeUnit.HOUR, 30);
        mockMvc.perform(put("/monitors/" + id + "/pause")
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(pauseRequest)))
                .andExpect(status().isBadRequest());
    }
    @Test
    void shouldUnPauseMonitorSuccessfully() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name", "https://github.com",10));
        PauseRequest pauseRequest = new PauseRequest(TimeUnit.HOUR, 30);
        mockMvc.perform(put("/monitors/" + id + "/pause")
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(pauseRequest)))
                .andExpect(status().isNoContent());
        assertTrue(monitorRepository.findById(id).orElseThrow().getPausedUntil().isAfter(Instant.now()));
        mockMvc.perform(put("/monitors/" + id + "/unpause")
                .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isNoContent());
        assertNull(monitorRepository.findById(id).orElseThrow().getPausedUntil());

    }
    @Test
    void shouldNotCreateMonitorWithInvalidBody() throws Exception {
        MonitorRequest request = new MonitorRequest(null, null,10);
        mockMvc.perform(post("/monitors")
                .header("Authorization", "Bearer " + tokenUser1)
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(request)))
                .andExpect(status().isBadRequest());
    }
    @Test
    void shouldListInactivatedMonitors() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name", "https://github.com",10));
        createMonitor(tokenUser1, new MonitorRequest("Another name", "https://google.com",10));
        deactivateMonitor(id);
        mockMvc.perform(get("/monitors/inactive")
                .header("Authorization", "Bearer " + tokenUser1))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].id").value(id));
    }
    @Test
    void shouldNotListInactiveMonitorsOfOtherUsers() throws Exception {
        Long id = createMonitor(tokenUser1, new MonitorRequest("Name", "https://github.com",10));
        deactivateMonitor(id);
        String token = registerAndLogin("Pedro", "123");
        mockMvc.perform(get("/monitors/inactive")
                .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$").isEmpty());
    }
}



