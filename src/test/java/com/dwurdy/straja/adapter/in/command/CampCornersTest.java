package com.dwurdy.straja.adapter.in.command;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class CampCornersTest {
    @Test
    void acceptsTwoTriplesOrSixIntegers() {
        var expected = new CampCorners("-100,40,100", "160,-80,160");
        assertEquals(expected, CampCorners.split("-100,40,100 160,-80,160"));
        assertEquals(expected, CampCorners.split(" -100  40 100 160 -80 160 "));
    }

    @Test
    void rejectsWrongCountsMixedFormatsAndInvalidIntegers() {
        for (String input : new String[]{"", "1,2,3", "1 2 3 4 5", "1 2 3 4 5 6 7",
                "1,2,3 4,5,6 7,8,9", "1,2 3,4,5,6", "1,2,3 4 5 6", "1,2,3, 4,5,6",
                "1,,3 4,5,6", "1 2 3 4 5 x", "1 2 3 4 5 2147483648"}) {
            assertNull(CampCorners.split(input), input);
        }
    }
}
