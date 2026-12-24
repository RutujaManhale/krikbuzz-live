package com.krikbuzz.match;

import java.util.ArrayList;
import java.util.List;

/** Fictional squads for the demo match. */
public final class Teams {
    private static final List<String> A = List.of("Arjun Rao", "Vikram Shetty", "Rohan Kale", "Imran Qureshi",
            "Dev Malhotra", "Sameer Joshi", "Karan Bhatt", "Nikhil Pawar", "Farhan Ali", "Tejas More", "Yash Gokhale");
    private static final List<String> B = List.of("Kabir Sen", "Aditya Verma", "Manav Kapoor", "Harpreet Gill",
            "Zaid Khan", "Ritesh Nair", "Pranav Iyer", "Suresh Menon", "Ankit Chauhan", "Varun Dutta", "Mohit Saxena");

    /** Team A bats first in every game. */
    public static List<String> batting(int innings) { return innings == 1 ? A : B; }
    public static List<String> bowling(int innings) { return innings == 1 ? B : A; }

    public static List<String> all() {
        var all = new ArrayList<>(A);
        all.addAll(B);
        return all;
    }

    private Teams() { }
}
