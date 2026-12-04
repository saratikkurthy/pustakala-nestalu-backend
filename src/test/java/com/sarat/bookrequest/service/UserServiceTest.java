package com.sarat.bookrequest.service;

import com.sarat.bookrequest.dto.CreateUserRequest;
import com.sarat.bookrequest.dto.ProfileResponse;
import com.sarat.bookrequest.dto.UpdateProfileRequest;
import com.sarat.bookrequest.dto.UpdateUserRequest;
import com.sarat.bookrequest.dto.UserResponse;
import com.sarat.bookrequest.exception.BadRequestException;
import com.sarat.bookrequest.exception.ConflictException;
import com.sarat.bookrequest.exception.NotFoundException;
import com.sarat.bookrequest.model.AppUser;
import com.sarat.bookrequest.model.Role;
import com.sarat.bookrequest.repository.AppUserRepository;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;
import org.springframework.security.crypto.password.PasswordEncoder;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class UserServiceTest {

    @Mock
    private AppUserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @InjectMocks
    private UserService userService;

    private void stubEncoder() {
        when(passwordEncoder.encode(anyString()))
                .thenAnswer(inv -> "encoded:" + inv.getArgument(0));
        when(userRepository.save(any(AppUser.class)))
                .thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void createUser_encodesPasswordAndForcesChange() {
        stubEncoder();
        when(userRepository.existsByLoginId("ram")).thenReturn(false);

        UserResponse response = userService.createUser(
                new CreateUserRequest("ram", "Ram Kumar", "ram@example.com", "welcome1"));

        assertEquals("ram", response.loginId());
        assertEquals("USER", response.role());
        assertTrue(response.enabled());
        assertTrue(response.mustChangePassword());

        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        assertEquals("encoded:welcome1", captor.getValue().getPasswordHash());
        assertEquals(Role.USER, captor.getValue().getRole());
    }

    @Test
    void createUser_duplicateLoginId_throwsConflict() {
        when(userRepository.existsByLoginId("ram")).thenReturn(true);

        assertThrows(ConflictException.class, () -> userService.createUser(
                new CreateUserRequest("ram", "Ram Kumar", "ram@example.com", "welcome1")));
    }

    @Test
    void createUser_withHelperRole_createsHelper() {
        stubEncoder();
        when(userRepository.existsByLoginId("helper1")).thenReturn(false);

        UserResponse response = userService.createUser(
                new CreateUserRequest("helper1", "Helper One", "h@example.com",
                        "welcome1", Role.HELPER));

        assertEquals("HELPER", response.role());
        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        assertEquals(Role.HELPER, captor.getValue().getRole());
    }

    @Test
    void importUsers_withHelperRoleRow_createsHelper() {
        when(passwordEncoder.encode(anyString()))
                .thenAnswer(inv -> "encoded:" + inv.getArgument(0));
        when(userRepository.existsByLoginId("helper1")).thenReturn(false);

        String csv = "loginId,displayName,email,defaultPassword,role\n"
                + "helper1,Helper One,h@example.com,pass1234,HELPER\n";

        var result = userService.importUsers(csv);

        assertEquals(1, result.imported());
        assertEquals(0, result.failed());
        ArgumentCaptor<AppUser> captor = ArgumentCaptor.forClass(AppUser.class);
        verify(userRepository).save(captor.capture());
        assertEquals(Role.HELPER, captor.getValue().getRole());
    }

    @Test
    void setEnabled_disablesUser() {
        stubEncoder();
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        UserResponse response = userService.setEnabled(1L, false);

        assertFalse(response.enabled());
    }

    @Test
    void setEnabled_adminCannotBeDisabled() {
        AppUser admin = new AppUser("admin", "Admin", "a@example.com", "hash", Role.ADMIN);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));

        assertThrows(BadRequestException.class, () -> userService.setEnabled(1L, false));
    }

    @Test
    void setEnabled_unknownUser_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> userService.setEnabled(99L, true));
    }

    @Test
    void resetPassword_setsNewHashAndForcesChange() {
        stubEncoder();
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "oldhash", Role.USER);
        user.setMustChangePassword(false);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        UserResponse response = userService.resetPassword(1L, "newpass1");

        assertTrue(response.mustChangePassword());
        assertEquals("encoded:newpass1", user.getPasswordHash());
    }

    @Test
    void listUsers_mapsAllUsers() {
        AppUser a = new AppUser("ram", "Ram", "r@example.com", "h", Role.USER);
        AppUser b = new AppUser("sita", "Sita", "s@example.com", "h", Role.USER);
        when(userRepository.findAllByOrderByCreatedAtAsc()).thenReturn(List.of(a, b));

        List<UserResponse> users = userService.listUsers();

        assertEquals(2, users.size());
        assertEquals("ram", users.get(0).loginId());
        assertEquals("sita", users.get(1).loginId());
    }

    @Test
    void importUsers_createsValidRowsAndReportsBadOnes() {
        when(passwordEncoder.encode(anyString()))
                .thenAnswer(inv -> "encoded:" + inv.getArgument(0));
        when(userRepository.existsByLoginId("ram")).thenReturn(false);
        when(userRepository.existsByLoginId("sita")).thenReturn(true); // duplicate

        String csv = "loginId,displayName,email,defaultPassword\n"
                + "ram,Ram Kumar,ram@example.com,pass1234\n"
                + "sita,Sita Devi,sita@example.com,pass1234\n"
                + "bad,Bad Email,not-an-email,pass1234\n";

        var result = userService.importUsers(csv);

        assertEquals(1, result.imported());
        assertEquals(2, result.failed());
        verify(userRepository).save(any(AppUser.class));
    }

    @Test
    void importUsers_missingHeader_throwsBadRequest() {
        assertThrows(BadRequestException.class,
                () -> userService.importUsers("loginId,displayName\nram,Ram\n"));
    }

    @Test
    void updateUser_changesNameEmailAndRole() {
        stubEncoder();
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        UserResponse response = userService.updateUser(1L,
                new UpdateUserRequest("  Rama Rao  ", " rama@example.com ", Role.HELPER));

        assertEquals("ram", response.loginId());
        assertEquals("Rama Rao", response.displayName());
        assertEquals("rama@example.com", response.email());
        assertEquals("HELPER", response.role());
        assertEquals("Rama Rao", user.getDisplayName());
        assertEquals(Role.HELPER, user.getRole());
    }

    @Test
    void updateUser_blankEmail_clearsEmailAndKeepsRole() {
        stubEncoder();
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        UserResponse response = userService.updateUser(1L,
                new UpdateUserRequest("Ram Kumar", "  ", null));

        assertNull(response.email());
        assertEquals("USER", response.role());
        assertNull(user.getEmail());
    }

    @Test
    void updateUser_invalidEmail_throwsBadRequest() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);
        when(userRepository.findById(1L)).thenReturn(Optional.of(user));

        assertThrows(BadRequestException.class, () -> userService.updateUser(1L,
                new UpdateUserRequest("Ram Kumar", "not-an-email", null)));
        assertEquals("ram@example.com", user.getEmail());
    }

    @Test
    void updateUser_demotingLastAdmin_throwsBadRequest() {
        AppUser admin = new AppUser("admin", "Admin", "a@example.com", "hash", Role.ADMIN);
        when(userRepository.findById(1L)).thenReturn(Optional.of(admin));
        when(userRepository.countByRole(Role.ADMIN)).thenReturn(1L);

        assertThrows(BadRequestException.class, () -> userService.updateUser(1L,
                new UpdateUserRequest("Admin", "a@example.com", Role.USER)));
        assertEquals(Role.ADMIN, admin.getRole());
    }

    @Test
    void updateUser_demotingAdminWhenAnotherExists_ok() {
        stubEncoder();
        AppUser admin = new AppUser("admin2", "Second Admin", "b@example.com", "hash", Role.ADMIN);
        when(userRepository.findById(2L)).thenReturn(Optional.of(admin));
        when(userRepository.countByRole(Role.ADMIN)).thenReturn(2L);

        UserResponse response = userService.updateUser(2L,
                new UpdateUserRequest("Second Admin", "b@example.com", Role.HELPER));

        assertEquals("HELPER", response.role());
        assertEquals(Role.HELPER, admin.getRole());
    }

    @Test
    void updateUser_unknownUser_throwsNotFound() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThrows(NotFoundException.class, () -> userService.updateUser(99L,
                new UpdateUserRequest("Nobody", null, null)));
    }

    @Test
    void getProfile_returnsOwnDetails() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);

        ProfileResponse profile = userService.getProfile(user);

        assertEquals("ram", profile.loginId());
        assertEquals("Ram Kumar", profile.displayName());
        assertEquals("ram@example.com", profile.email());
        assertEquals("USER", profile.role());
    }

    @Test
    void updateProfile_updatesNameAndEmail() {
        stubEncoder();
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);

        ProfileResponse profile = userService.updateProfile(user,
                new UpdateProfileRequest("  R. Kumar  ", "  new@example.com  "));

        assertEquals("R. Kumar", profile.displayName());
        assertEquals("new@example.com", profile.email());
        assertEquals("R. Kumar", user.getDisplayName());
        assertEquals("new@example.com", user.getEmail());
    }

    @Test
    void updateProfile_blankEmail_clearsIt() {
        stubEncoder();
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);

        ProfileResponse profile = userService.updateProfile(user,
                new UpdateProfileRequest("Ram Kumar", "  "));

        assertNull(profile.email());
        assertNull(user.getEmail());
    }

    @Test
    void updateProfile_invalidEmail_rejected() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);

        assertThrows(BadRequestException.class, () -> userService.updateProfile(user,
                new UpdateProfileRequest("Ram Kumar", "not-an-email")));
        assertEquals("ram@example.com", user.getEmail());
    }

    @Test
    void updateProfile_blankName_rejected() {
        AppUser user = new AppUser("ram", "Ram Kumar", "ram@example.com", "hash", Role.USER);

        assertThrows(BadRequestException.class, () -> userService.updateProfile(user,
                new UpdateProfileRequest("   ", "ram@example.com")));
        assertEquals("Ram Kumar", user.getDisplayName());
    }
}
