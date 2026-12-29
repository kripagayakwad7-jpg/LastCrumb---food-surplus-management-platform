package com.lastcrumb.android.ui.home;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotNull;
import static org.junit.Assert.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;

import androidx.arch.core.executor.testing.InstantTaskExecutorRule;
import com.lastcrumb.android.data.model.Listing;
import com.lastcrumb.android.data.repository.RestaurantRepository;
import java.util.Collections;
import java.util.List;
import org.junit.Rule;
import org.junit.Test;

public class RestaurantMenuViewModelTest {

    @Rule
    public InstantTaskExecutorRule instantRule = new InstantTaskExecutorRule();

    @Test
    public void emitsMenuItemsIncludingSoldOut() {
        RestaurantRepository repo = mock(RestaurantRepository.class);
        Listing openItem = new Listing();
        openItem.id = 1L;
        openItem.availableQty = 3;
        Listing soldOutItem = new Listing();
        soldOutItem.id = 2L;
        soldOutItem.availableQty = 0;

        doAnswer(inv -> {
            RestaurantRepository.MenuCallback cb = inv.getArgument(1);
            cb.onSuccess(List.of(openItem, soldOutItem));
            return null;
        }).when(repo).loadMenu(eq(7L), any());

        RestaurantMenuViewModel vm = new RestaurantMenuViewModel(repo);
        vm.loadMenu(7L);

        RestaurantMenuViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertFalse(state.loading);
        assertEquals(2, state.items.size());
        assertEquals(0, state.items.get(1).availableQty);
    }

    @Test
    public void emitsEmptyStateWhenMenuIsEmpty() {
        RestaurantRepository repo = mock(RestaurantRepository.class);
        doAnswer(inv -> {
            RestaurantRepository.MenuCallback cb = inv.getArgument(1);
            cb.onSuccess(Collections.emptyList());
            return null;
        }).when(repo).loadMenu(eq(7L), any());

        RestaurantMenuViewModel vm = new RestaurantMenuViewModel(repo);
        vm.loadMenu(7L);

        RestaurantMenuViewModel.UiState state = vm.getUiState().getValue();
        assertNotNull(state);
        assertTrue(state.isEmpty());
    }
}
