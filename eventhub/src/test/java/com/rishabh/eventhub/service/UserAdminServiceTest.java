package com.rishabh.eventhub.service;

import com.rishabh.eventhub.dto.UserResponse;
import com.rishabh.eventhub.entity.Role;
import com.rishabh.eventhub.entity.User;
import com.rishabh.eventhub.exception.InvalidRequestException;
import com.rishabh.eventhub.exception.ResourceNotFoundException;
import com.rishabh.eventhub.repository.UserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class UserAdminServiceTest {

    private static final String ADMIN_EMAIL = "admin@eventhub.com";

    @Mock private UserRepository userRepository;
    @InjectMocks private UserAdminService userAdminService;

    private User user(Long id, String email, Role role) {
        return User.builder().id(id).name("Test").email(email)
                .password("hash").role(role).build();
    }

    @Test
    void changeRole_promotesUser() {
        User rahul = user(2L, "rahul@example.com", Role.USER);
        when(userRepository.findById(2L)).thenReturn(Optional.of(rahul));
        when(userRepository.save(any(User.class))).thenAnswer(inv -> inv.getArgument(0));

        UserResponse response = userAdminService.changeRole(ADMIN_EMAIL, 2L, Role.ORGANIZER);

        assertThat(response.role()).isEqualTo(Role.ORGANIZER);
        verify(userRepository).save(rahul);
    }

    @Test
    void changeRole_ownRole_throws() {
        User admin = user(1L, ADMIN_EMAIL, Role.ADMIN);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThatThrownBy(() -> userAdminService.changeRole(ADMIN_EMAIL, 1L, Role.USER))
                .isInstanceOf(InvalidRequestException.class)
                .hasMessageContaining("own role");

        assertThat(admin.getRole()).isEqualTo(Role.ADMIN);
        verify(userRepository, never()).save(any());
    }

    @Test
    void changeRole_unknownUser_throws() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> userAdminService.changeRole(ADMIN_EMAIL, 99L, Role.ORGANIZER))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}