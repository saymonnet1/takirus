package com.dozor.common;

import static org.junit.Assert.assertEquals;

import org.junit.Test;

/** The plus sign, spaces and dashes must never reach the activation server. */
public class PhoneNumbersTest {

    @Test
    public void internationalFormatLosesThePlus() {
        assertEquals("79521234567", PhoneNumbers.normalize("+7 952 123-45-67"));
        assertEquals("79521234567", PhoneNumbers.normalize("+79521234567"));
    }

    @Test
    public void plainDigitsPassThrough() {
        assertEquals("79521234567", PhoneNumbers.normalize("79521234567"));
        assertEquals("79521234567", PhoneNumbers.normalize(" 7952 123 45 67 "));
    }

    @Test
    public void russianTrunkPrefixBecomesSeven() {
        assertEquals("79521234567", PhoneNumbers.normalize("8 (952) 123-45-67"));
        assertEquals("79521234567", PhoneNumbers.normalize("8 952 123 45 67"));
        assertEquals("79521234567", PhoneNumbers.normalize("89521234567"));
    }

    @Test
    public void otherLengthsAreNotRewritten() {
        assertEquals("8952123456", PhoneNumbers.normalize("8 952 123 456"));
        assertEquals("12345678", PhoneNumbers.normalize("12345678"));
    }

    @Test
    public void emptyInputStaysEmpty() {
        assertEquals("", PhoneNumbers.normalize(""));
        assertEquals("", PhoneNumbers.normalize(null));
        assertEquals("", PhoneNumbers.normalize("+"));
    }
}
