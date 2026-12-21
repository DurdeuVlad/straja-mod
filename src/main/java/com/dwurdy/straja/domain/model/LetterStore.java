package com.dwurdy.straja.domain.model;

import java.util.ArrayList;
import java.util.List;

/** Letters that still wait for their recipient, in sending order. */
public class LetterStore {
    public long nextNumber = 1;
    public List<Letter> letters = new ArrayList<>();

    /** A written letter, or one item forwarded with its full data. */
    public static class Letter {
        public String id = "";
        public String recipient = "";
        public String sender = "";
        public String senderUuid = "";
        public String title = "";
        /** Book pages; empty when the letter carries an item instead. */
        public List<String> pages = new ArrayList<>();
        public String itemId = "";
        public int itemCount;
        public String itemSnbt = "";
        public long createdAt;
    }
}
