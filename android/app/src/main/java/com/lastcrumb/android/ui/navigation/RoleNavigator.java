package com.lastcrumb.android.ui.navigation;

import android.app.Activity;
import android.content.Intent;
import com.lastcrumb.android.data.model.UserRole;
import com.lastcrumb.android.ui.home.AdminHomeActivity;
import com.lastcrumb.android.ui.home.CustomerHomeActivity;
import com.lastcrumb.android.ui.home.RestaurantHomeActivity;
import com.lastcrumb.android.ui.login.LoginActivity;

public final class RoleNavigator {

    private RoleNavigator() {
    }

    public static void navigateToHome(Activity from, UserRole role) {
        Class<?> target = switch (role) {
            case CUSTOMER -> CustomerHomeActivity.class;
            case RESTAURANT -> RestaurantHomeActivity.class;
            case ADMIN -> AdminHomeActivity.class;
        };
        Intent intent = new Intent(from, target);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }

    public static void navigateToLogin(Activity from) {
        Intent intent = new Intent(from, LoginActivity.class);
        intent.setFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_CLEAR_TASK);
        from.startActivity(intent);
        from.finish();
    }
}
