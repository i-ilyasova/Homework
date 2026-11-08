package ru.reviewparser.dto;

/**
 * Ответ на запрос парсинга. status: QUEUED — книга поставлена в очередь,
 * ALREADY_RUNNING — эта книга уже парсится.
 */
public record ParseResponse(long artId, String status) {
}
