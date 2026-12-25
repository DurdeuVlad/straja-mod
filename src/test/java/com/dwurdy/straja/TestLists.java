package com.dwurdy.straja;

import java.util.List;

/** List helpers that Java 17 does not have ({@code List.getLast} came with Java 21). */
public final class TestLists {
    private TestLists() {}

    public static <T> T last(List<T> list) {
        return list.get(list.size() - 1);
    }
}
