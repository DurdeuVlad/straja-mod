package com.dwurdy.straja.application.port.out;

import com.dwurdy.straja.domain.model.LetterStore;

/** Persistence boundary for letters that wait for delivery. */
public interface LetterRepository {
    LetterStore read();
    void write(LetterStore store);
}
