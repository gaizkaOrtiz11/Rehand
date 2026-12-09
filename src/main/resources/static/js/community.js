/*
 * Rehand: favorite toggle without a page reload (listing page). Progressive enhancement only:
 * the favorite button is a normal POST form and works the same without this file.
 *
 * Hook: <form data-favorite-form> containing
 *   <button data-label-on="Saved" data-label-off="Save" aria-pressed="true|false"> with a <svg> and a <span data-favorite-label>
 *   and, anywhere on the page, an element with data-favorite-count for the "Saved by N members" text.
 * The form is sent with fetch() and the header X-Requested-With: fetch; the server answers
 * {"favorited": true, "count": 3, "label": "Saved by 3 members"}. Any other answer (error page, login
 * redirect) falls back to a normal form submit, so the member sees the server's message.
 */
(function () {
    "use strict";

    if (!window.fetch || !window.FormData) {
        return;
    }

    function render(form, data) {
        var button = form.querySelector("button");
        if (button) {
            button.setAttribute("aria-pressed", data.favorited ? "true" : "false");
            var label = button.querySelector("[data-favorite-label]");
            if (label) {
                label.textContent = data.favorited ? button.getAttribute("data-label-on") : button.getAttribute("data-label-off");
            }
            var icon = button.querySelector("svg");
            if (icon) {
                icon.setAttribute("fill", data.favorited ? "currentColor" : "none");
            }
        }
        var count = document.querySelector("[data-favorite-count]");
        if (count && typeof data.label === "string") {
            count.textContent = data.label;
        }
    }

    document.addEventListener("submit", function (event) {
        var form = event.target;
        if (!form || !form.hasAttribute || !form.hasAttribute("data-favorite-form") || event.defaultPrevented) {
            return;
        }
        event.preventDefault();
        if (form.getAttribute("aria-busy") === "true") {
            return;
        }
        form.setAttribute("aria-busy", "true");

        // The CSRF token travels in the body (hidden _csrf input added by th:action) and, to be safe with
        // multipart parsing, also in the X-CSRF-TOKEN header that Spring Security reads first.
        var headers = { "X-Requested-With": "fetch", "Accept": "application/json" };
        var csrf = form.querySelector("input[name='_csrf']");
        if (csrf && csrf.value) {
            headers["X-CSRF-TOKEN"] = csrf.value;
        }

        fetch(form.action, {
            method: "POST",
            body: new FormData(form),
            credentials: "same-origin",
            headers: headers
        }).then(function (response) {
            var type = response.headers.get("Content-Type") || "";
            if (!response.ok || type.indexOf("application/json") === -1) {
                throw new Error("not json");
            }
            return response.json();
        }).then(function (data) {
            form.removeAttribute("aria-busy");
            render(form, data);
        }).catch(function () {
            form.removeAttribute("aria-busy");
            form.submit();
        });
    });
})();
