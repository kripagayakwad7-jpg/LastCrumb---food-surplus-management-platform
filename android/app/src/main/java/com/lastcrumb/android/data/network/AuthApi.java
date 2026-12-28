package com.lastcrumb.android.data.network;

import com.lastcrumb.android.data.model.AuthResponse;
import com.lastcrumb.android.data.model.LoginRequest;
import com.lastcrumb.android.data.model.RegisterRequest;
import com.lastcrumb.android.data.model.UserSummary;
import retrofit2.Call;
import retrofit2.http.Body;
import retrofit2.http.GET;
import retrofit2.http.POST;

public interface AuthApi {

    @POST("api/v1/auth/register")
    Call<AuthResponse> register(@Body RegisterRequest request);

    @POST("api/v1/auth/login")
    Call<AuthResponse> login(@Body LoginRequest request);

    @GET("api/v1/auth/me")
    Call<UserSummary> me();
}
