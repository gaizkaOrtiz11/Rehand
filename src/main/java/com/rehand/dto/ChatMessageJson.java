package com.rehand.dto;

/**
 * One message in the JSON of {@code GET /api/messages/{id}/since}: {@code sentAt} is ISO local date-time
 * ("2026-12-06T14:05:00"), {@code mine} is true for the viewer's own messages. The body is plain text: the
 * script inserts it with textContent.
 */
public record ChatMessageJson(Long id, boolean mine, String body, String sentAt) {
}
