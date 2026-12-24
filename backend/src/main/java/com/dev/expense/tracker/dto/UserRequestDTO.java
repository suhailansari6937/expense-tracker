package com.dev.expense.tracker.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Email;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class UserRequestDTO {

    private String name;
    @NotBlank
    @Email
    private String email;
    @NotBlank(message = "Password is required")
    private String password;

}
