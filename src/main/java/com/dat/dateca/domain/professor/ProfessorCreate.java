package com.dat.dateca.domain.professor;

public record ProfessorCreate(
        Long registrationNumber,
        String name,
        String phone,
        @jakarta.validation.constraints.NotBlank @jakarta.validation.constraints.Email String email
) {
}
