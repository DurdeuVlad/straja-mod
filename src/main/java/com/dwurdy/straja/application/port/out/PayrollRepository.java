package com.dwurdy.straja.application.port.out;

import com.dwurdy.straja.domain.model.PayrollStore;

/** Persistence boundary for pay ranks and payroll members. */
public interface PayrollRepository {
    PayrollStore read();
    void write(PayrollStore store);
}
