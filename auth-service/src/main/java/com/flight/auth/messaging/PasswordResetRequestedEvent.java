package com.flight.auth.messaging;

import java.time.LocalDateTime;

public class PasswordResetRequestedEvent {

    private Long userId;
    private String fullName;
    private String email;
    private String resetToken;
    private LocalDateTime expiryTime;

    public PasswordResetRequestedEvent() {
    }

    public PasswordResetRequestedEvent(Long userId, String fullName, String email, String resetToken, LocalDateTime expiryTime) {
        this.userId = userId;
        this.fullName = fullName;
        this.email = email;
        this.resetToken = resetToken;
        this.expiryTime = expiryTime;
    }

    public Long getUserId() {
        return userId;
    }

    public void setUserId(Long userId) {
        this.userId = userId;
    }

    public String getFullName() {
        return fullName;
    }

    public void setFullName(String fullName) {
        this.fullName = fullName;
    }

    public String getEmail() {
        return email;
    }

    public void setEmail(String email) {
        this.email = email;
    }

    public String getResetToken() {
        return resetToken;
    }

    public void setResetToken(String resetToken) {
        this.resetToken = resetToken;
    }

    public LocalDateTime getExpiryTime() {
        return expiryTime;
    }

    public void setExpiryTime(LocalDateTime expiryTime) {
        this.expiryTime = expiryTime;
    }
}
