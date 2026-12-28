package com.lastcrumb.android.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.repository.ListingRepository;
import java.math.BigDecimal;
import java.util.Collections;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;

public class CustomerHomeViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    @Test
    public void emitsListingsOnSuccess() {
        ListingRepository repo = mock(ListingRepository.class);
        Listing item = new Listing();
        item.id = 1L;
        item.title = "Veg Thali";
        item.price = new BigDecimal("60.00");
        item.availableQty = 5;

        doAnswer(inv -> {
            ListingRepository.ListingsCallback cb = inv.getArgument(2);
            cb.onSuccess(List.of(item));
            return null;
        }).when(repo).loadListings(eq(0), eq(20), any());

        CustomerHomeViewModel vm = new CustomerHomeViewModel(repo);
        vm.loadListings();

        CustomerHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertFalse(state.isEmpty());
        assertNull(state.errorMessage);
        assertEquals(1, state.listings.size());
        assertEquals("Veg Thali", state.listings.get(0).title);
    }

    @Test
    public void emitsEmptyStateWhenNoListingsReturned() {
        ListingRepository repo = mock(ListingRepository.class);
        doAnswer(inv -> {
            ListingRepository.ListingsCallback cb = inv.getArgument(2);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(repo).loadListings(eq(0), eq(20), any());

        CustomerHomeViewModel vm = new CustomerHomeViewModel(repo);
        vm.loadListings();

        CustomerHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertTrue(state.isEmpty());
        assertNull(state.errorMessage);
    }

    @Test
    public void emitsErrorStateOnFailure() {
        ListingRepository repo = mock(ListingRepository.class);
        doAnswer(inv -> {
            ListingRepository.ListingsCallback cb = inv.getArgument(2);
            cb.onError("Cannot reach server. Check your connection and try again.");
            return null;
        }).when(repo).loadListings(eq(0), eq(20), any());

        CustomerHomeViewModel vm = new CustomerHomeViewModel(repo);
        vm.loadListings();

        CustomerHomeViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertFalse(state.isEmpty());
        assertEquals("Cannot reach server. Check your connection and try again.", state.errorMessage);
    }
}
