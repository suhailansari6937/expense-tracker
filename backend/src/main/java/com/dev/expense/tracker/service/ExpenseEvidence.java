package com.dev.expense.tracker.service;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.dev.expense.tracker.dto.AiExpenseResponseDTO;
import com.dev.expense.tracker.dto.ValidAmount;
import jakarta.validation.Validator;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.time.format.ResolverStyle;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

// Model fields are evidence to verify, never authoritative transaction values.
record ExpenseEvidence(@JsonProperty(required = true) String amount,
                       @JsonProperty(required = true) String description,
                       @JsonProperty(required = true) String dateText, String category) {
    static final List<String> CATEGORIES = List.of("Food", "Groceries", "Transport", "Shopping",
            "Housing", "Utilities", "Healthcare", "Education", "Entertainment", "Travel", "Other");

    private static final Pattern DATE = Pattern.compile(
            "(?iU)\\b(?:today|yesterday|tomorrow|aaj|kal|आज|कल|परसों|parso|"
            + "\\d{4}-\\d{2}-\\d{2}|\\d{1,2}[/-]\\d{1,2}[/-]\\d{2,4}|"
            + "\\d{1,2} [a-z]{3,9} \\d{4})\\b");
    private static final Pattern PAST = Pattern.compile(
            "(?iU)\\b(?:paid|spent|bought|kiya|kiye|diya|diye|lage|tha|thi|liya|"
            + "खर्चे|किया|किए|किये|दिया|दिए|लगे|था|थी|खरीदा|लिया)\\b");
    private static final Pattern FUTURE = Pattern.compile(
            "(?iU)\\b(?:will|tomorrow|karunga|karungi|dena|करूँगा|करूंगा|करूँगी|देना)\\b");
    private static final Pattern NUMBER = Pattern.compile("(?U)[+−-]?\\s*\\d+(?:[.,]\\d+)*");
    private static final Pattern MONEY = Pattern.compile(
            "(?U)(?:\\d+|\\d{1,3}(?:,\\d{2})*,\\d{3})(?:\\.\\d+)?");
    private static final Pattern FOREIGN = Pattern.compile(
            "(?iU)[$€£¥]|\\b(?:usd|eur|gbp|dollars?|euros?|aed|cad|aud)\\b");

    private record AmountCheck(@ValidAmount BigDecimal value) {}

    AiExpenseResponseDTO review(String input, LocalDate today, Validator validator) {
        var questions = new ArrayList<String>();
        BigDecimal verified = verifyAmount(input, validator);
        if (verified == null) questions.add("What was the exact amount for one expense in INR?");

        String title = description == null ? "" : description.strip();
        if (title.isBlank() || title.length() > 150 || !input.contains(title)
                || title.codePoints().noneMatch(Character::isLetter)) {
            title = null;
            questions.add("What did you spend it on?");
        }

        LocalDate date = verifyDate(input, today);
        if (date == null) questions.add("Which date did you spend it on? Please use YYYY-MM-DD.");
        String suggestion = title == null ? "Other" : CATEGORIES.stream()
                .filter(name -> category != null && name.equalsIgnoreCase(category.strip()))
                .findFirst().orElse("Other");
        if ("Other".equals(suggestion)) questions.add("Please check the category.");
        return new AiExpenseResponseDTO(verified, title, suggestion, date, true, questions);
    }

    private BigDecimal verifyAmount(String input, Validator validator) {
        if (amount == null || !MONEY.matcher(amount).matches() || FOREIGN.matcher(input).find()) return null;
        String withoutDate = DATE.matcher(input).replaceAll(" ");
        var numbers = NUMBER.matcher(withoutDate);
        if (!numbers.find() || !numbers.group().strip().equals(amount)) return null;
        // Reject a fragment of a decimal, a negative amount, or a choice between several values.
        String prefix = withoutDate.substring(0, numbers.start()).stripTrailing();
        if (prefix.matches(".*[.−-]\\s*₹?") || numbers.find()) return null;
        BigDecimal value = new BigDecimal(amount.replace(",", ""));
        return validator.validate(new AmountCheck(value)).isEmpty() ? value : null;
    }

    private LocalDate verifyDate(String input, LocalDate today) {
        if (dateText == null || FUTURE.matcher(input).find()) return null;
        var dates = DATE.matcher(input);
        if (!dates.find() || !dates.group().equalsIgnoreCase(dateText) || dates.find()) return null;
        return switch (dateText.toLowerCase(Locale.ROOT)) {
            case "today", "aaj", "आज" -> today;
            case "yesterday" -> today.minusDays(1);
            case "kal", "कल" -> PAST.matcher(input).find() ? today.minusDays(1) : null;
            default -> explicitDate(dateText, today);
        };
    }

    private static LocalDate explicitDate(String text, LocalDate today) {
        try {
            var format = text.contains(" ")
                    ? DateTimeFormatter.ofPattern("d MMMM uuuu", Locale.ENGLISH)
                        .withResolverStyle(ResolverStyle.STRICT)
                    : DateTimeFormatter.ISO_LOCAL_DATE;
            LocalDate date = LocalDate.parse(text, format);
            return date.isAfter(today) ? null : date;
        } catch (DateTimeParseException ambiguousOrInvalid) {
            return null;
        }
    }
}
