package com.example.studypoint.practicetest

/**
 * A short/long (written) question from the "Shorts" or "Longs" tab of the
 * StudyPoint spreadsheet. Columns: id, class_num, subject, chapter_number,
 * chapter_name, question, answer, marks.
 */
data class WrittenQuestion(
    val id: Int,
    val classNum: String,
    val subject: String,
    val chapterNumber: String,
    val chapterName: String,
    val question: String,
    val answer: String,
    val marks: String,
    /**
     * True when the raw sheet text carried a textbook exercise label
     * ("Exercise 1.1 Q1(i):"). Captured at parse time in PaperRepository,
     * BEFORE PaperGeneratorActivity.cleanPaperText strips that label for
     * display — the Exercise mode filter must not depend on text that
     * display cleaning has already removed (bug 24 Dec 2026: Exercise
     * mode showed nothing for every subject).
     */
    val isExercise: Boolean = false,
    /** Textbook exercise group parsed from the raw label at parse time,
     *  e.g. "Exercise 1.1" / "Review Exercise 9" (2 Jan 2027: Exercise
     *  mode is exercise-wise, never topic-wise). "" when the sheet label
     *  carries no exercise number. */
    val exerciseGroup: String = "",
    /** True when the raw label marks a Physics numerical, e.g.
     *  "Exercise 10 Q4 (Numerical):" — shown in its own Numericals
     *  sub-group inside the exercise. */
    val isNumerical: Boolean = false,
    /** Book question number inside the exercise, parsed from the raw
     *  label ("Exercise 1.1 Q6(iii):" -> 6; 2 Jan 2027: inside an
     *  exercise questions read Q1, Q2, ... Q9 like the book, each Q
     *  holding all its parts together). 0 when the label has no Q. */
    val exerciseQ: Int = 0,
    /** Book part inside that Q: "i" / "ii" / "iii" / "iv" ("" = none). */
    val exercisePart: String = "",
    /** True when the raw label is a chapter Example ("Example 1.1:",
     *  "Sample Example 1:") — shown under Examples / Numericals. */
    val isExample: Boolean = false
) {
    /** Display label used for chapter selection/filtering, e.g. "Chapter 12: Waves". */
    val chapterLabel: String
        get() = when {
            chapterName.isNotBlank() && chapterNumber.isNotBlank() -> "Chapter $chapterNumber: $chapterName"
            chapterName.isNotBlank() -> chapterName
            chapterNumber.isNotBlank() -> "Chapter $chapterNumber"
            else -> "General"
        }

    /** Numeric marks if the sheet provides them, else 0. */
    val marksValue: Int
        get() = marks.filter { it.isDigit() }.toIntOrNull() ?: 0

    /**
     * Marks for paper totals: sheet marks when present, else the board
     * default (Short = 2, Long = 5). Most sheet rows carry no marks, and
     * counting them as 0 printed a wrong Total Marks (25 Dec 2026:
     * 4 MCQs + 1 Short + 3 Long showed "4").
     */
    fun marksOrDefault(isLong: Boolean): Int =
        if (marksValue > 0) marksValue else if (isLong) 5 else 2
}
