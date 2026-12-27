package com.lastcrumb.common.notification;

/**
 * Dependency inversion seam: log-backed today, swappable for Firebase/SMS later.
 */
public interface Notifier {

    void send(Long userId, String message);
}
