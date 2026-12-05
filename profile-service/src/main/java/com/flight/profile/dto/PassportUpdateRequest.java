package com.flight.profile.dto;

import jakarta.validation.constraints.Future;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import java.time.LocalDate;

public class PassportUpdateRequest {

    @NotBlank(message = "Passport number is required")
    @Pattern(regexp = "^[A-Za-z0-9-]{5,20}$", message = "Passport number must be 5-20 letters, digits or dashes")
    private String passportNumber;

    @Future(message = "Passport expiry date must be in the future")
    private LocalDate passportExpiryDate;
    private String passportIssuingCountry;

    public PassportUpdateRequest() {
    }

    public String getPassportNumber() {
        return passportNumber;
    }

    public void setPassportNumber(String passportNumber) {
        this.passportNumber = passportNumber;
    }

    public LocalDate getPassportExpiryDate() {
        return passportExpiryDate;
    }

    public void setPassportExpiryDate(LocalDate passportExpiryDate) {
        this.passportExpiryDate = passportExpiryDate;
    }

    public String getPassportIssuingCountry() {
        return passportIssuingCountry;
    }

    public void setPassportIssuingCountry(String passportIssuingCountry) {
        this.passportIssuingCountry = passportIssuingCountry;
    }
}
