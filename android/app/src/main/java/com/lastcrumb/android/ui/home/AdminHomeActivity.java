package com.lastcrumb.android.ui.home;

import com.lastcrumb.android.R;

public class AdminHomeActivity extends BaseRoleHomeActivity {

    @Override
    protected int titleRes() {
        return R.string.admin_home_title;
    }

    @Override
    protected int bodyRes() {
        return R.string.admin_home_body;
    }
}
