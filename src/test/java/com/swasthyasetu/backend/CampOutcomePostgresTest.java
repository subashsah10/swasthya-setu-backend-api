package com.swasthyasetu.backend;

import com.swasthyasetu.backend.repository.CampOutcomeRepository;
import com.swasthyasetu.backend.repository.HealthCampRepository;
import com.swasthyasetu.backend.repository.NgoUserRepository;
import com.swasthyasetu.backend.service.AuthService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@AutoConfigureMockMvc
class CampOutcomePostgresTest extends PostgresTestBase {

    private static final String CAMP_TITLE = "Camp outcome PostgreSQL fixture";
    private static final String EMPTY_CAMP_TITLE = "Camp outcome empty fixture";
    private static final String USER_EMAIL = "camp-outcome-postgres@example.org";
    private static final String PASSWORD = "camp-outcome-postgres-password";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Autowired
    private HealthCampRepository healthCampRepository;

    @Autowired
    private CampOutcomeRepository campOutcomeRepository;

    @Autowired
    private NgoUserRepository ngoUserRepository;

    @Autowired
    private AuthService authService;

    @BeforeEach
    void clearFixtures() {
        deleteFixtures();
        NgoUserEntity user = new NgoUserEntity();
        user.setEmail(USER_EMAIL);
        user.setPasswordHash(authService.hashPassword(PASSWORD));
        user.setOrganizationName("Camp outcome test");
        user.setRole("NGO");
        user.setActive(true);
        ngoUserRepository.save(user);
    }

    @AfterEach
    void removeFixtures() {
        deleteFixtures();
    }

    @Test
    void flywayV5PersistsAndReadsOutcomesAndEnforcesUniqueCampId() throws Exception {
        HealthCampEntity camp = healthCampRepository.save(newCamp(CAMP_TITLE));
        HealthCampEntity campWithoutOutcome =
                healthCampRepository.save(newCamp(EMPTY_CAMP_TITLE));
        String token = authService.authenticate(USER_EMAIL, PASSWORD)
                .orElseThrow().token();
        String authorization = "Bearer " + token;

        mockMvc.perform(get("/api/v2/camps/{id}/outcome", camp.getId()))
                .andExpect(status().isUnauthorized());

        mockMvc.perform(post("/api/v2/camps/{id}/outcome", camp.getId())
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "attendees": 18,
                                  "servicesDelivered": "Screening, vaccination",
                                  "notes": "Follow-up required",
                                  "reportedBy": "spoofed@example.org"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.campId").value(camp.getId()))
                .andExpect(jsonPath("$.attendees").value(18))
                .andExpect(jsonPath("$.referrals").value(0))
                .andExpect(jsonPath("$.reportedBy").value(USER_EMAIL));

        mockMvc.perform(get("/api/v2/camps/{id}/outcome", camp.getId())
                        .header("Authorization", authorization))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.notes").value("Follow-up required"))
                .andExpect(jsonPath("$.reportedBy").value(USER_EMAIL));

        assertEquals(CampStatus.COMPLETED,
                healthCampRepository.findById(camp.getId()).orElseThrow().getStatus());
        assertEquals(1, jdbcTemplate.queryForObject(
                "select count(*) from audit_logs where actor_email = ? "
                        + "and action = 'REPORT_OUTCOME' and target_entity = 'HealthCamp' "
                        + "and target_id = ?",
                Integer.class,
                USER_EMAIL,
                camp.getId().toString()
        ));

        mockMvc.perform(post("/api/v2/camps/{id}/outcome", camp.getId())
                        .header("Authorization", authorization)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"attendees\":18}"))
                .andExpect(status().isConflict());
        mockMvc.perform(get("/api/v2/camps/{id}/outcome", campWithoutOutcome.getId())
                        .header("Authorization", authorization))
                .andExpect(status().isNotFound());

        CampOutcomeEntity duplicate = new CampOutcomeEntity();
        duplicate.setCampId(camp.getId());
        duplicate.setAttendees(1);
        duplicate.setReferrals(0);
        duplicate.setReportedBy(USER_EMAIL);
        assertThrows(DataIntegrityViolationException.class,
                () -> campOutcomeRepository.saveAndFlush(duplicate));
        assertEquals(1, campOutcomeRepository.findByCampId(camp.getId()).stream().count());
    }

    private HealthCampEntity newCamp(String title) {
        HealthCampEntity camp = new HealthCampEntity();
        camp.setTitle(title);
        camp.setLocality("PostgreSQL outcome locality");
        camp.setStatus(CampStatus.PLANNED);
        camp.setActive(true);
        camp.setDemoData(false);
        return camp;
    }

    private void deleteFixtures() {
        jdbcTemplate.update(
                "delete from camp_outcomes where camp_id in "
                        + "(select id from health_camps where title in (?, ?))",
                CAMP_TITLE,
                EMPTY_CAMP_TITLE
        );
        jdbcTemplate.update(
                "delete from health_camps where title in (?, ?)",
                CAMP_TITLE,
                EMPTY_CAMP_TITLE
        );
        Optional<NgoUserEntity> user = ngoUserRepository.findByEmailIgnoreCase(USER_EMAIL);
        user.ifPresent(ngoUserRepository::delete);
    }
}
