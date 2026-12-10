package edu.batchmaker.security;

import edu.batchmaker.repository.FacultyRepository;
import edu.batchmaker.repository.StudentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * Object-level (ownership) authorization for {@code @PreAuthorize} SpEL, exposed
 * as the bean {@code access}.
 *
 * <p>Role gates ({@code hasAnyRole(...)}) answer "may this kind of user do this";
 * these methods answer the orthogonal question "does this record belong to the
 * caller", so a FACULTY or STUDENT can read and edit their own data without
 * being able to pass someone else's id (horizontal IDOR).
 *
 * <p>Usage: {@code @PreAuthorize("hasAnyRole('ADMIN','HOD') or @access.isSelfFaculty(#id)")}.
 */
@Component("access")
@RequiredArgsConstructor
public class AccessGuard {

    private final FacultyRepository facultyRepository;
    private final StudentRepository studentRepository;

    /** True when the current principal is the login account linked to this faculty row. */
    public boolean isSelfFaculty(Long facultyId) {
        Long userId = currentUserId();
        return userId != null && facultyId != null
                && facultyRepository.findById(facultyId)
                    .map(f -> f.getUser() != null && userId.equals(f.getUser().getId()))
                    .orElse(false);
    }

    /** True when the current principal is the login account linked to this student row. */
    public boolean isSelfStudent(Long studentId) {
        Long userId = currentUserId();
        return userId != null && studentId != null
                && studentRepository.findById(studentId)
                    .map(s -> s.getUser() != null && userId.equals(s.getUser().getId()))
                    .orElse(false);
    }

    private Long currentUserId() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AppUserPrincipal principal)) {
            return null;
        }
        return principal.getId();
    }
}
