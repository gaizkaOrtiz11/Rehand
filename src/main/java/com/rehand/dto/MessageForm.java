package com.rehand.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import com.rehand.domain.Message;

/**
 * The text of a chat message (the reply form, the "Message seller" form on the listing page and the
 * first message from an order). The body is trimmed here; {@link Message#cleanBody(String)} applies the
 * final rules (line breaks, 1 to {@value Message#BODY_MAX} characters) in the service.
 */
public class MessageForm {

    @NotBlank(message = "Write a message first.")
    @Size(max = Message.BODY_MAX, message = "A message can be up to 1000 characters long.")
    private String body;

    public MessageForm() {
    }

    public String getBody() {
        return body;
    }

    public void setBody(String body) {
        this.body = body == null ? null : body.strip();
    }
}
