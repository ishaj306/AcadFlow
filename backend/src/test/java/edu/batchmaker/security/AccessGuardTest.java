package edu.batchmaker.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import edu.batchmaker.domain.entity.Faculty;
import edu.batchmaker.domain.entity.Role;
import edu.batchmaker.domain.entity.Student;
import edu.batchmaker.domain.entity.User;
import edu.batchmaker.domain.enums.RoleName;
import edu.batchmaker.repository.FacultyRepository;
import edu.batchmaker.repository.StudentRepository;
import java.util.Optional;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Ownership checks behind {@code @access.isSelfFaculty} / {@code @access.isSelfStudent}:
 * a FACULTY or STUDENT may reach their own record and nobody else's.
 */
class AccessGuardTest {

    private final FacultyRepository facultyRepository = mock(FacultyRepository.class);
    private final StudentRepository studentRepository = mock(StudentRepository.class);
    private final AccessGuard guard = new AccessGuard(facultyRepository, studentRepository);

    private User userA;
    private User userB;

    @BeforeEach
    void setUp() {
        userA = user(10L, RoleName.FACULTY);
        userB = user(20L, RoleName.FACULTY);

        Faculty facultyA = new Faculty();
        facultyA.setUser(userA);
        Faculty facultyB = new Faculty();
        facultyB.setUser(userB);
        Faculty unlinked = new Faculty();

        when(facultyRepository.findById(1L)).thenReturn(Optional.of(facultyA));
        when(facultyRepository.findById(2L)).thenReturn(Optional.of(facultyB));
        when(facultyRepository.findById(3L)).thenReturn(Optional.of(unlinked));
        when(facultyRepository.findById(99L)).thenReturn(Optional.empty());

        Student studentA = new Student();
        studentA.setUser(userA);
        Student studentB = new Student();
        studentB.setUser(userB);
        when(studentRepository.findById(1L)).thenReturn(Optional.of(studentA));
        when(studentRepository.findById(2L)).thenReturn(Optional.of(studentB));
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void facultyMayReachTheirOwnRecordOnly() {
        signIn(userA);

        assertThat(guard.isSelfFaculty(1L)).isTrue();
        assertThat(guard.isSelfFaculty(2L)).isFalse();
    }

    @Test
    void unlinkedMissingOrNullFacultyIsNeverSelf() {
        signIn(userA);

        assertThat(guard.isSelfFaculty(3L)).isFalse();
        assertThat(guard.isSelfFaculty(99L)).isFalse();
        assertThat(guard.isSelfFaculty(null)).isFalse();
    }

    @Test
    void studentMayReachTheirOwnRecordOnly() {
        signIn(userB);

        assertThat(guard.isSelfStudent(2L)).isTrue();
        assertThat(guard.isSelfStudent(1L)).isFalse();
        assertThat(guard.isSelfStudent(null)).isFalse();
    }

    @Test
    void anonymousOrForeignPrincipalIsNeverSelf() {
        assertThat(guard.isSelfFaculty(1L)).isFalse();

        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("someone", null, java.util.List.of()));
        assertThat(guard.isSelfFaculty(1L)).isFalse();
        assertThat(guard.isSelfStudent(1L)).isFalse();
    }

    private static User user(Long id, RoleName roleName) {
        Role role = new Role();
        role.setName(roleName);
        User user = new User();
        user.setId(id);
        user.setUsername("user" + id);
        user.setRole(role);
        return user;
    }

    private static void signIn(User user) {
        AppUserPrincipal principal = new AppUserPrincipal(user);
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, principal.getAuthorities()));
    }
}
