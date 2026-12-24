package com.dev.expense.tracker.controller;

import com.dev.expense.tracker.dto.AiExpenseRequestDTO;
import com.dev.expense.tracker.dto.AiExpenseResponseDTO;
import com.dev.expense.tracker.service.AiExpenseService;
import jakarta.validation.Valid;
import org.springframework.http.CacheControl;
import org.springframework.http.converter.HttpMessageNotReadableException;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.security.Principal;

@RestController
@RequestMapping("/expenses/ai")
public class AiExpenseController {
    private final AiExpenseService service;

    public AiExpenseController(AiExpenseService service) {
        this.service = service;
    }

    @PostMapping("/extract")
    public ResponseEntity<AiExpenseResponseDTO> extract(@Valid @RequestBody AiExpenseRequestDTO request, Principal principal) {
        return ResponseEntity.ok().cacheControl(CacheControl.noStore()).body(service.extract(principal.getName(), request.text()));
    }

    // Default validation diagnostics can include the user's rejected sentence.
    @ExceptionHandler({MethodArgumentNotValidException.class, HttpMessageNotReadableException.class})
    public ResponseEntity<Map<String, String>> invalidInput() {
        return ResponseEntity.badRequest().cacheControl(CacheControl.noStore())
                .body(Map.of("message", "Provide one expense in 1 to 500 characters."));
    }

    @ExceptionHandler(ResponseStatusException.class)
    public ResponseEntity<Map<String, String>> extractionError(ResponseStatusException error) {
        return ResponseEntity.status(error.getStatusCode()).cacheControl(CacheControl.noStore())
                .body(Map.of("message", error.getReason()));
    }
}
