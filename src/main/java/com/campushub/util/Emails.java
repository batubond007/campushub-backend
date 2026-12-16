package com.campushub.util;

import java.util.Locale;
import java.util.regex.Pattern;

public final class Emails {

	/** COD-137: the user code of a METU student-number address, "e" and six digits (e.g. {@code e123456}). */
	private static final Pattern STUDENT_NUMBER_USER = Pattern.compile("e\\d{6}");

	private Emails() {
	}

	/** E-mails are compared and stored trimmed and lower-case, so "Ayse@METU.edu.tr " is the same account. */
	public static String normalize(String email) {
		return (email == null) ? "" : email.trim().toLowerCase(Locale.ROOT);
	}

	/** The part after the last {@code @}, e.g. {@code metu.edu.tr}. */
	public static String domain(String normalizedEmail) {
		int at = normalizedEmail.lastIndexOf('@');
		return (at < 0) ? "" : normalizedEmail.substring(at + 1);
	}

	/**
	 * COD-137: true for a student-number address such as {@code e123456@metu.edu.tr}. The same mailbox also has a
	 * name.surname address, so only that one may sign up and each student has one account.
	 */
	public static boolean isStudentNumberAddress(String normalizedEmail) {
		int at = normalizedEmail.lastIndexOf('@');
		return at > 0 && STUDENT_NUMBER_USER.matcher(normalizedEmail.substring(0, at)).matches();
	}

}
