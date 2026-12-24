package com.vernudesk.assistant.internal;

/**
 * The language the assistant answers in: the one of the interface, which the browser sends (VD-049,
 * ADR-0013 section 4). It needs no authorization; English when the browser sends none.
 */
enum AnswerLanguage {

	ENGLISH("en", "English"), SPANISH("es", "Spanish");

	private final String code;
	private final String englishName;

	AnswerLanguage(String code, String englishName) {
		this.code = code;
		this.englishName = englishName;
	}

	/**
	 * @param code {@code en}, {@code es} or {@code null}
	 * @throws InvalidQuestionException for any other code
	 */
	static AnswerLanguage of(String code) {
		if (code == null) {
			return ENGLISH;
		}
		for (var language : values()) {
			if (language.code.equals(code)) {
				return language;
			}
		}
		throw new InvalidQuestionException("The language must be en or es");
	}

	/** The code the browser sends and the turns keep: {@code en} or {@code es}. */
	String code() {
		return code;
	}

	/** The name the instructions to the model use. */
	String englishName() {
		return englishName;
	}
}
