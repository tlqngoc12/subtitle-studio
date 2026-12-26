package com.subtitlestudio.novel;

import com.subtitlestudio.profile.FieldError;
import java.util.List;

/** A saved find/replace pair failed validation; carries every rejected field. */
public class InvalidSavedReplacementException extends RuntimeException {

    private final List<FieldError> errors;

    public InvalidSavedReplacementException(List<FieldError> errors) {
        super("Invalid saved replacement: " + errors.stream().map(FieldError::field).toList());
        this.errors = List.copyOf(errors);
    }

    public List<FieldError> errors() {
        return errors;
    }
}
