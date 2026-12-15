package com.dat.dateca.domain.student;

import com.fasterxml.jackson.annotation.JsonProperty;
import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.nio.charset.StandardCharsets;

public record StudentRegistration(
        @NotNull Long registrationNumber,
        @NotBlank String name,
        @NotBlank String phone,
        @NotBlank @Email String email,
        @JsonProperty(access = JsonProperty.Access.WRITE_ONLY)
        @NotBlank @Size(min = 12) String password
) {
    @AssertTrue(message = "A senha deve ter no máximo 72 bytes")
    public boolean isPasswordLengthValid() {
        return password == null || password.getBytes(StandardCharsets.UTF_8).length <= 72;
    }

    public StudentCadastro perfil() {
        return new StudentCadastro(registrationNumber, name, phone, email);
    }

    @Override
    public String toString() {
        return "StudentRegistration[registrationNumber=" + registrationNumber + "]";
    }
}
