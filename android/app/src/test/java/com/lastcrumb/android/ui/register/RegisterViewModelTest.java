package com.lastcrumb.android.ui.register;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.data.repository.AuthRepository;
import org.junit.Rule;
import org.junit.Test;

public class RegisterViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    private RegisterViewModel createViewModel(AuthRepository repo) {
        return new RegisterViewModel(repo) {
            @Override
            protected boolean isValidEmail(String email) {
                return email.contains("@") && email.contains(".");
            }
        };
    }

    @Test
    public void rejectsAdminRoleBeforeCallingApi() {
        AuthRepository repo = mock(AuthRepository.class);
        RegisterViewModel vm = createViewModel(repo);

        vm.register("admin@example.com", "password123", null, UserRole.ADMIN);

        RegisterViewModel.RegisterUiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertNull(state.authenticatedRole);
        assertEquals("Choose Customer or Restaurant", state.errorMessage);
        verifyNoInteractions(repo);
    }

    @Test
    public void rejectsShortPasswordBeforeCallingApi() {
        AuthRepository repo = mock(AuthRepository.class);
        RegisterViewModel vm = createViewModel(repo);

        vm.register("user@example.com", "short", null, UserRole.CUSTOMER);

        RegisterViewModel.RegisterUiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertNull(state.authenticatedRole);
        assertEquals("Password must be 8 to 72 characters", state.errorMessage);
        verifyNoInteractions(repo);
    }

    @Test
    public void emitsAuthenticatedRoleOnSuccess() {
        AuthRepository repo = mock(AuthRepository.class);
        doAnswer(inv -> {
            AuthRepository.AuthCallback cb = inv.getArgument(4);
            cb.onSuccess(UserRole.RESTAURANT, "chef@example.com");
            return null;
        }).when(repo).register(eq("chef@example.com"), eq("password123"), eq("9876543210"), eq(UserRole.RESTAURANT), any());

        RegisterViewModel vm = createViewModel(repo);
        vm.register("  chef@example.com ", "password123", "9876543210", UserRole.RESTAURANT);

        RegisterViewModel.RegisterUiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertEquals(UserRole.RESTAURANT, state.authenticatedRole);
        assertNull(state.errorMessage);
    }

    @Test
    public void surfacesServerDuplicateEmailMessage() {
        AuthRepository repo = mock(AuthRepository.class);
        doAnswer(inv -> {
            AuthRepository.AuthCallback cb = inv.getArgument(4);
            cb.onError("An account with this email already exists");
            return null;
        }).when(repo).register(eq("dup@example.com"), eq("password123"), any(), eq(UserRole.CUSTOMER), any());

        RegisterViewModel vm = createViewModel(repo);
        vm.register("dup@example.com", "password123", null, UserRole.CUSTOMER);

        RegisterViewModel.RegisterUiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertNull(state.authenticatedRole);
        assertEquals("An account with this email already exists", state.errorMessage);
    }
}
