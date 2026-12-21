package com.dwurdy.straja.domain.model;

import java.util.LinkedHashMap;
import java.util.Map;
import java.util.TreeMap;

/** Pay ranks and payroll members set in game, over the configured salaries. */
public class PayrollStore {
    /** Pay rank name to its hourly wage in Brass coins. */
    public Map<String, Integer> ranks = new TreeMap<>();
    /** Player UUID to payroll entry. */
    public Map<String, Member> members = new LinkedHashMap<>();
    public Long lastPaydayAt = null;

    public static class Member {
        public String name = "";
        public String rank = "";
        /** Unpaid online time; only members who are not on the guard roll use it. */
        public long unpaidSeconds;
    }
}
