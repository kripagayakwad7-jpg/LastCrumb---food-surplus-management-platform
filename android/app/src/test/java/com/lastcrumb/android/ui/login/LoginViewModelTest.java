package com.lastcrumb.android.ui.login;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.data.repository.AuthRepository;
import org.junit.Rule;
import org.junit.Test;

public class LoginViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    private LoginViewModel createViewModel(AuthRepository repo) {
        return new LoginViewModel(repo) {
            @Override
            protected boolean isValidEmail(String email) {
                return email.contains("@") && email.contains(".");
            }
        };
    }

    @Test
    public void routesImmediatelyWhenValidSessionExists() {
        AuthRepository repo = mock(AuthRepository.class);
        when(repo.hasValidSession()).thenReturn(true);
        when(repo.getSavedRole()).thenReturn(UserRole.RESTAURANT);

        LoginViewModel vm = createViewModel(repo);
        vm.checkExistingSession();

        LoginViewModel.LoginUiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertEquals(UserRole.RESTAURANT, state.authenticatedRole);
    }

    @Test
    public void rejectsInvalidEmailBeforeCallingApi() {
        AuthRepository repo = mock(AuthRepository.class);
        LoginViewModel vm = createViewModel(repo);

        vm.login("not-an-email", "password123");

        LoginViewModel.LoginUiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertNotNull(state.errorMessage);
        assertNull(state.authenticatedRole);
        verifyNoInteractions(repo);
    }

    @Test
    public void emitsAuthenticatedRoleOnSuccessfulLogin() {
        AuthRepository repo = mock(AuthRepository.class);
        doAnswer(inv -> {
            AuthRepository.LoginCallback cb = inv.getArgument(2);
            cb.onSuccess(UserRole.CUSTOMER, "asha@example.com");
            return null;
        }).when(repo).login(eq("asha@example.com"), eq("password123"), any());

        LoginViewModel vm = createViewModel(repo);
        vm.login("  asha@example.com  ", "password123");

        LoginViewModel.LoginUiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertEquals(UserRole.CUSTOMER, state.authenticatedRole);
        assertNull(state.errorMessage);
    }
}
