package com.lastcrumb.android.data.network;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.lastcrumb.android.data.storage.TokenStorage;
import java.io.IOException;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;
import org.junit.Test;

public class SessionExpirationInterceptorTest {

    private Response responseFor(Request request, int code) {
        return new Response.Builder()
                .request(request)
                .protocol(Protocol.HTTP_1_1)
                .code(code)
                .message(code == 401 ? "Unauthorized" : "OK")
                .body(ResponseBody.create("{}", MediaType.get("application/json")))
                .build();
    }

    @Test
    public void clearsTokenAndNotifiesOn401ForSignedInRequest() throws IOException {
        TokenStorage storage = mock(TokenStorage.class);
        SessionExpirationInterceptor.ExpiryListener listener = mock(SessionExpirationInterceptor.ExpiryListener.class);
        SessionExpirationInterceptor interceptor = new SessionExpirationInterceptor(storage, listener);

        Request request = new Request.Builder()
                .url("http://10.0.2.2:8080/api/v1/auth/me")
                .header("Authorization", "Bearer expired-token")
                .build();
        Interceptor.Chain chain = mock(Interceptor.Chain.class);
        when(chain.request()).thenReturn(request);
        when(chain.proceed(request)).thenReturn(responseFor(request, 401));

        interceptor.intercept(chain);

        verify(storage).clear();
        verify(listener).onSessionExpired();
    }

    @Test
    public void ignores401OnLoginRequest() throws IOException {
        TokenStorage storage = mock(TokenStorage.class);
        SessionExpirationInterceptor.ExpiryListener listener = mock(SessionExpirationInterceptor.ExpiryListener.class);
        SessionExpirationInterceptor interceptor = new SessionExpirationInterceptor(storage, listener);

        Request request = new Request.Builder()
                .url("http://10.0.2.2:8080/api/v1/auth/login")
                .header("Authorization", "Bearer stale-token")
                .build();
        Interceptor.Chain chain = mock(Interceptor.Chain.class);
        when(chain.request()).thenReturn(request);
        when(chain.proceed(request)).thenReturn(responseFor(request, 401));

        interceptor.intercept(chain);

        verify(storage, never()).clear();
        verify(listener, never()).onSessionExpired();
    }

    @Test
    public void ignores401OnRegisterRequest() throws IOException {
        TokenStorage storage = mock(TokenStorage.class);
        SessionExpirationInterceptor.ExpiryListener listener = mock(SessionExpirationInterceptor.ExpiryListener.class);
        SessionExpirationInterceptor interceptor = new SessionExpirationInterceptor(storage, listener);

        Request request = new Request.Builder()
                .url("http://10.0.2.2:8080/api/v1/auth/register")
                .build();
        Interceptor.Chain chain = mock(Interceptor.Chain.class);
        when(chain.request()).thenReturn(request);
        when(chain.proceed(request)).thenReturn(responseFor(request, 401));

        interceptor.intercept(chain);

        verify(storage, never()).clear();
        verify(listener, never()).onSessionExpired();
    }

    @Test
    public void doesNotClearTokenOn200() throws IOException {
        TokenStorage storage = mock(TokenStorage.class);
        SessionExpirationInterceptor.ExpiryListener listener = mock(SessionExpirationInterceptor.ExpiryListener.class);
        SessionExpirationInterceptor interceptor = new SessionExpirationInterceptor(storage, listener);

        Request request = new Request.Builder()
                .url("http://10.0.2.2:8080/api/v1/auth/me")
                .header("Authorization", "Bearer valid-token")
                .build();
        Interceptor.Chain chain = mock(Interceptor.Chain.class);
        when(chain.request()).thenReturn(request);
        when(chain.proceed(request)).thenReturn(responseFor(request, 200));

        interceptor.intercept(chain);

        verify(storage, never()).clear();
        verify(listener, never()).onSessionExpired();
    }
}
