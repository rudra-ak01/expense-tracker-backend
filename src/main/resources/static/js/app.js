// Small progressive enhancements shared by every page.
// Everything here is optional: without JavaScript the pages still work.
(function () {
    "use strict";

    // ---------- Confirm dialog for destructive forms ----------
    // <form data-confirm="Delete this?" data-confirm-action="Delete"> ... </form>
    let dialog = null;

    function getDialog() {
        if (dialog) {
            return dialog;
        }
        dialog = document.createElement("dialog");
        dialog.className = "confirm-dialog";
        dialog.setAttribute("aria-labelledby", "confirmTitle");
        dialog.innerHTML =
            "<form method='dialog'>" +
            "  <div class='confirm-icon' aria-hidden='true'>!</div>" +
            "  <h3 id='confirmTitle'>Are you sure?</h3>" +
            "  <p class='confirm-message'></p>" +
            "  <div class='confirm-actions'>" +
            "    <button value='cancel' class='btn btn-ghost'>Cancel</button>" +
            "    <button value='confirm' class='btn btn-danger'>Delete</button>" +
            "  </div>" +
            "</form>";
        document.body.appendChild(dialog);
        return dialog;
    }

    document.addEventListener("submit", function (event) {
        const form = event.target;
        if (!form.matches("form[data-confirm]") || form.dataset.confirmed === "true") {
            return;
        }
        event.preventDefault();

        const d = getDialog();
        if (typeof d.showModal !== "function") {
            // Very old browser: fall back to the native prompt
            if (window.confirm(form.dataset.confirm)) {
                form.dataset.confirmed = "true";
                form.requestSubmit ? form.requestSubmit() : form.submit();
            }
            return;
        }

        d.querySelector(".confirm-message").textContent = form.dataset.confirm;
        d.querySelector("button[value='confirm']").textContent = form.dataset.confirmAction || "Delete";
        d.returnValue = "";
        d.showModal();
        d.querySelector("button[value='cancel']").focus();

        d.addEventListener("close", function onClose() {
            d.removeEventListener("close", onClose);
            if (d.returnValue === "confirm") {
                form.dataset.confirmed = "true";
                form.requestSubmit ? form.requestSubmit() : form.submit();
            }
        });
    }, true);

    // ---------- Prevent double submits: "Saving…" state ----------
    document.addEventListener("submit", function (event) {
        const form = event.target;
        if (event.defaultPrevented || (form.method || "").toLowerCase() !== "post") {
            return;
        }
        const button = event.submitter || form.querySelector("button[type='submit'], button:not([type])");
        if (!button || button.dataset.noLoading !== undefined) {
            return;
        }
        // Defer so the button's own value is still submitted
        setTimeout(function () {
            button.disabled = true;
            button.classList.add("is-loading");
            if (button.dataset.loadingText) {
                button.textContent = button.dataset.loadingText;
            }
        }, 0);
    });

    // Restore buttons when the page is shown from the back/forward cache
    window.addEventListener("pageshow", function (event) {
        if (event.persisted) {
            document.querySelectorAll("button.is-loading").forEach(function (b) {
                b.disabled = false;
                b.classList.remove("is-loading");
            });
        }
    });

    // ---------- Dismissible alerts ----------
    document.querySelectorAll(".alert").forEach(function (alert) {
        const close = document.createElement("button");
        close.type = "button";
        close.className = "alert-close";
        close.setAttribute("aria-label", "Dismiss message");
        close.textContent = "×";
        close.addEventListener("click", function () { alert.remove(); });
        alert.appendChild(close);

        // Success messages fade out on their own; errors stay until dismissed
        if (alert.classList.contains("alert-success")) {
            setTimeout(function () {
                alert.classList.add("is-leaving");
                setTimeout(function () { alert.remove(); }, 300);
            }, 5000);
        }
    });

    // ---------- Show / hide password ----------
    document.querySelectorAll("input[type='password']").forEach(function (input) {
        const wrapper = document.createElement("div");
        wrapper.className = "password-field";
        input.parentNode.insertBefore(wrapper, input);
        wrapper.appendChild(input);

        const toggle = document.createElement("button");
        toggle.type = "button";
        toggle.className = "password-toggle";
        toggle.textContent = "Show";
        toggle.setAttribute("aria-label", "Show password");
        toggle.addEventListener("click", function () {
            const hidden = input.type === "password";
            input.type = hidden ? "text" : "password";
            toggle.textContent = hidden ? "Hide" : "Show";
            toggle.setAttribute("aria-label", hidden ? "Hide password" : "Show password");
        });
        wrapper.appendChild(toggle);
    });

    // ---------- Spatial glass: light follows the pointer, cards tilt toward it ----------
    // Sets --mx/--my (highlight position) and --rx/--ry (tilt) used by style.css
    if (window.matchMedia("(hover: hover) and (pointer: fine)").matches) {
        const reduceMotion = window.matchMedia("(prefers-reduced-motion: reduce)");
        const MAX_TILT = 4; // degrees

        document.querySelectorAll(".summary-card, .shortcut, .total-item").forEach(function (card) {
            let frame = 0;

            card.addEventListener("pointermove", function (event) {
                cancelAnimationFrame(frame);
                frame = requestAnimationFrame(function () {
                    const box = card.getBoundingClientRect();
                    const x = (event.clientX - box.left) / box.width;
                    const y = (event.clientY - box.top) / box.height;
                    card.style.setProperty("--mx", (x * 100).toFixed(1) + "%");
                    card.style.setProperty("--my", (y * 100).toFixed(1) + "%");
                    if (!reduceMotion.matches) {
                        card.style.setProperty("--ry", ((x - 0.5) * MAX_TILT).toFixed(2) + "deg");
                        card.style.setProperty("--rx", ((0.5 - y) * MAX_TILT).toFixed(2) + "deg");
                    }
                });
            });

            card.addEventListener("pointerleave", function () {
                cancelAnimationFrame(frame);
                card.style.removeProperty("--rx");
                card.style.removeProperty("--ry");
            });
        });
    }

    // ---------- Collapse filter panels on small screens ----------
    // <details data-collapse-mobile open> stays open on desktop, starts closed on phones
    if (window.matchMedia("(max-width: 760px)").matches) {
        document.querySelectorAll("details[data-collapse-mobile]").forEach(function (d) {
            if (d.dataset.collapseMobile !== "keep-open") {
                d.open = false;
            }
        });
    }
})();
