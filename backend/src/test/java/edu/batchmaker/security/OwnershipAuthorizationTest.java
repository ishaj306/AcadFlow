package edu.batchmaker.security;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

/**
 * Proves the {@code @access} ownership expressions are actually wired into the
 * scoped endpoints: the path id reaches the guard (parameter names resolve), a
 * "not yours" answer is a 403, and ADMIN/HOD bypass it. The guard's own logic is
 * covered by {@link AccessGuardTest}.
 */
@SpringBootTest
@AutoConfigureMockMvc
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:h2:mem:batchmaker_ownership_test;DB_CLOSE_DELAY=-1",
        "batchmaker.bootstrap.admin-password=test-admin-password"
})
class OwnershipAuthorizationTest {

    private static final long OWN_ID = 7L;
    private static final long OTHER_ID = 8L;

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean(name = "access")
    private AccessGuard access;

    @BeforeEach
    void stubGuard() {
        when(access.isSelfFaculty(any())).thenReturn(false);
        when(access.isSelfStudent(any())).thenReturn(false);
        when(access.isSelfFaculty(OWN_ID)).thenReturn(true);
        when(access.isSelfStudent(OWN_ID)).thenReturn(true);
    }

    @Test
    @WithMockUser(roles = "FACULTY")
    void facultyCannotReadAnotherFacultysRecordAvailabilityLeavesOrTimetable() throws Exception {
        mockMvc.perform(get("/api/faculty/" + OTHER_ID)).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty/" + OTHER_ID + "/availability")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/faculty/" + OTHER_ID + "/leaves")).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/timetable/faculty/" + OTHER_ID)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "FACULTY")
    void facultyPassesAuthorizationForTheirOwnAvailability() throws Exception {
        // Past authorization, the empty test database has no such faculty: 404, not 403.
        mockMvc.perform(get("/api/faculty/" + OWN_ID + "/availability")).andExpect(status().isNotFound());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentCannotReadAnotherStudentsTimetable() throws Exception {
        mockMvc.perform(get("/api/timetable/student/" + OTHER_ID)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "STUDENT")
    void studentCannotReadAFacultyTimetable() throws Exception {
        mockMvc.perform(get("/api/timetable/faculty/" + OTHER_ID)).andExpect(status().isForbidden());
    }

    @Test
    @WithMockUser(roles = "HOD")
    void hodIsNotSubjectToTheOwnershipCheck() throws Exception {
        mockMvc.perform(get("/api/faculty/" + OTHER_ID + "/availability")).andExpect(status().isNotFound());
    }
}
