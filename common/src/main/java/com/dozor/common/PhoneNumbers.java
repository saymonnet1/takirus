package com.dozor.common;

/**
 * Phone numbers are typed by people: "+7 952 123-45-67", "8 (952) 123 45 67"
 * and "+79521234567" all mean the same thing. The activation server expects bare
 * digits, so everything else is dropped on the way out.
 */
public final class PhoneNumbers {

    private PhoneNumbers() { }

    /** @return only the digits of the number; never null. */
    public static String normalize(String raw) {
        if (raw == null) return "";
        return raw.replaceAll("[^0-9]", "");
    }
}
