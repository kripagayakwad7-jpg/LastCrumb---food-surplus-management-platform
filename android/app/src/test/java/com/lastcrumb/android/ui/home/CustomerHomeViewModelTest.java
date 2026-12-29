package com.lastcrumb.android.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.AvailabilityStatus;
import com.lastcrumb.android.data.model.RestaurantBrowseItem;
import com.lastcrumb.android.data.repository.RestaurantRepository;
import java.util.Collections;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;

public class CustomerHomeViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    @Test
    public void emitsRestaurantsOnSuccess() {
        RestaurantRepository repo = mock(RestaurantRepository.class);
        RestaurantBrowseItem item = new RestaurantBrowseItem();
        item.id = 1L;
        item.name = "Annapurna Kitchen";
        item.availabilityStatus = AvailabilityStatus.OPEN;
        item.availableCount = 4;

        doAnswer(inv -> {
            RestaurantRepository.RestaurantsCallback cb = inv.getArgument(0);
            cb.onSuccess(List.of(item));
            return null;
        }).when(repo).browseRestaurants(any());

        CustomerHomeViewModel vm = new CustomerHomeViewModel(repo);
        vm.loadRestaurants();

        CustomerHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertFalse(state.isEmpty());
        assertNull(state.errorMessage);
        assertEquals(1, state.restaurants.size());
        assertEquals("Annapurna Kitchen", state.restaurants.get(0).name);
    }

    @Test
    public void emitsEmptyStateWhenNoRestaurantsReturned() {
        RestaurantRepository repo = mock(RestaurantRepository.class);
        doAnswer(inv -> {
            RestaurantRepository.RestaurantsCallback cb = inv.getArgument(0);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(repo).browseRestaurants(any());

        CustomerHomeViewModel vm = new CustomerHomeViewModel(repo);
        vm.loadRestaurants();

        CustomerHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertTrue(state.isEmpty());
        assertNull(state.errorMessage);
    }

    @Test
    public void emitsErrorStateOnFailure() {
        RestaurantRepository repo = mock(RestaurantRepository.class);
        doAnswer(inv -> {
            RestaurantRepository.RestaurantsCallback cb = inv.getArgument(0);
            cb.onError("Cannot reach server. Check your connection and try again.");
            return null;
        }).when(repo).browseRestaurants(any());

        CustomerHomeViewModel vm = new CustomerHomeViewModel(repo);
        vm.loadRestaurants();

        CustomerHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertFalse(state.isEmpty());
        assertEquals("Cannot reach server. Check your connection and try again.", state.errorMessage);
    }
}
