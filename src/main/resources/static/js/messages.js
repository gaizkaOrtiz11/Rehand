/*
 * Rehand: live updates of a conversation (messages/thread.html). Progressive enhancement: the page works
 * fully without this file (the reply form posts and the page reloads).
 *
 * The message list <ol id="chat-log"> carries:
 *   data-poll-url   GET endpoint that returns the messages newer than ?after=<id> as JSON
 *                   [{"id":12,"mine":false,"body":"...","sentAt":"2026-12-06T14:05:00"}]
 *   data-after      id of the newest message on the page
 *   data-last-day   ISO date of the newest message, so a date divider is added when a new day starts
 *   data-admin      present when an administrator reads the conversation (no "Sent" label on bubbles)
 *
 * Every 8 seconds, and only while the tab is visible, the script asks for newer messages and appends them
 * as bubbles. Text goes in with textContent only, never as HTML. The server marks the fetched messages read.
 * After three failed requests in a row (for example the session ended) the script stops quietly.
 */
(function () {
    "use strict";

    var POLL_MS = 8000;
    var MAX_FAILURES = 3;

    var log = document.getElementById("chat-log");
    if (!log || !window.fetch) {
        return;
    }
    var url = log.getAttribute("data-poll-url");
    var after = parseInt(log.getAttribute("data-after"), 10) || 0;
    var lastDay = log.getAttribute("data-last-day") || "";
    var showStatus = !log.hasAttribute("data-admin");
    var failures = 0;
    var timer = null;
    var busy = false;

    function pad(n) {
        return n < 10 ? "0" + n : String(n);
    }

    function isoDay(date) {
        return date.getFullYear() + "-" + pad(date.getMonth() + 1) + "-" + pad(date.getDate());
    }

    function dayLabel(day) {
        var today = new Date();
        if (day === isoDay(today)) {
            return "Today";
        }
        var yesterday = new Date(today.getFullYear(), today.getMonth(), today.getDate() - 1);
        return day === isoDay(yesterday) ? "Yesterday" : day;
    }

    function element(tag, className, text) {
        var el = document.createElement(tag);
        if (className) {
            el.className = className;
        }
        if (text !== undefined) {
            el.textContent = text;
        }
        return el;
    }

    function nearBottom() {
        var rect = log.getBoundingClientRect();
        return rect.bottom - window.innerHeight < 160;
    }

    function append(message) {
        if (typeof message.id !== "number" || message.id <= after || document.getElementById("m" + message.id)) {
            return null;
        }
        var sentAt = String(message.sentAt || "");
        var day = sentAt.slice(0, 10);
        if (day && day !== lastDay) {
            var divider = element("li", "chat__day");
            var dayTime = element("time", "", dayLabel(day));
            dayTime.setAttribute("datetime", day);
            divider.appendChild(dayTime);
            log.appendChild(divider);
            lastDay = day;
        }

        var item = element("li", "chat__msg is-arriving" + (message.mine ? " is-mine" : ""));
        item.id = "m" + message.id;
        item.appendChild(element("p", "chat__bubble", String(message.body || "")));
        var meta = element("p", "chat__meta");
        var time = element("time", "", sentAt.slice(11, 16));
        time.setAttribute("datetime", sentAt.slice(0, 16).replace("T", " "));
        meta.appendChild(time);
        if (message.mine && showStatus) {
            meta.appendChild(element("span", "", "Sent"));
        }
        item.appendChild(meta);
        log.appendChild(item);
        after = message.id;
        log.setAttribute("data-after", String(after));
        return item;
    }

    function reveal(items) {
        window.requestAnimationFrame(function () {
            window.requestAnimationFrame(function () {
                for (var i = 0; i < items.length; i++) {
                    items[i].classList.remove("is-arriving");
                    items[i].classList.add("is-arrived");
                }
            });
        });
    }

    function poll() {
        if (busy || document.visibilityState !== "visible") {
            return;
        }
        busy = true;
        var stick = nearBottom();
        fetch(url + "?after=" + encodeURIComponent(after), {
            credentials: "same-origin",
            headers: { "Accept": "application/json" }
        }).then(function (response) {
            var type = response.headers.get("Content-Type") || "";
            if (!response.ok || response.redirected || type.indexOf("application/json") === -1) {
                throw new Error("Unexpected answer: " + response.status);
            }
            return response.json();
        }).then(function (messages) {
            failures = 0;
            if (!Array.isArray(messages) || messages.length === 0) {
                return;
            }
            log.hidden = false;
            var added = [];
            for (var i = 0; i < messages.length; i++) {
                var item = append(messages[i]);
                if (item) {
                    added.push(item);
                }
            }
            var empty = document.querySelector(".chat__empty");
            if (empty && added.length > 0) {
                empty.hidden = true;
            }
            reveal(added);
            if (stick && added.length > 0) {
                added[added.length - 1].scrollIntoView({ block: "nearest" });
            }
        }).catch(function () {
            failures++;
            if (failures >= MAX_FAILURES) {
                stop();
            }
        }).then(function () {
            busy = false;
        });
    }

    function start() {
        if (timer === null && failures < MAX_FAILURES) {
            timer = window.setInterval(poll, POLL_MS);
        }
    }

    function stop() {
        if (timer !== null) {
            window.clearInterval(timer);
            timer = null;
        }
    }

    document.addEventListener("visibilitychange", function () {
        if (document.visibilityState === "visible") {
            poll();
            start();
        } else {
            stop();
        }
    });

    if (document.visibilityState === "visible") {
        start();
    }
})();
