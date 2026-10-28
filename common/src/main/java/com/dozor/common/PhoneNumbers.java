package com.dozor.common;

/**
 * Phone numbers are typed by people: "+7 952 123-45-67", "8 (952) 123 45 67"
 * and "+79521234567" all mean the same thing. The activation server expects bare
 * digits in international form, so everything else is dropped on the way out and
 * the Russian trunk prefix 8 becomes 7.
 */
public final class PhoneNumbers {

    private PhoneNumbers() { }

    /** @return only the digits of the number, with the Russian 8 turned into 7; never null. */
    public static String normalize(String raw) {
        if (raw == null) return "";

        String digits = raw.replaceAll("[^0-9]", "");

        // Russia: "8 952 123 45 67" is the same number as "+7 952 123 45 67".
        if (digits.length() == 11 && digits.charAt(0) == '8') {
            digits = "7" + digits.substring(1);
        }
        return digits;
    }
}
