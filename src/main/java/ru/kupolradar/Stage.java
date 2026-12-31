package ru.kupolradar;

public enum Stage {
    /** Конструкция собрана неправильно. */
    BROKEN,
    SEARCHING,
    /** Результат получен и ждёт, пока его посмотрят. */
    REPORT,
    STASIS
}
