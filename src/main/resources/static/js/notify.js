(() => {
    const toastIcons = new Set(["success", "error", "warning", "info", "question"]);

    function toastMixin() {
        return window.Swal.mixin({
            toast: true,
            position: "top-end",
            showConfirmButton: false,
            timer: 3600,
            timerProgressBar: true,
            width: "24rem",
            customClass: { popup: "qr-toast" },
        });
    }

    function toast(message, icon = "info") {
        const title = String(message ?? "").trim();
        if (!title) {
            return;
        }
        const resolved = toastIcons.has(icon) ? icon : "info";
        if (window.Swal) {
            toastMixin().fire({ icon: resolved, title });
            return;
        }
        console.warn(title);
    }

    function confirmAction(options = {}) {
        const title = options.title || "계속할까요?";
        const text = options.text || "";
        const confirmText = options.confirmText || "확인";
        const cancelText = options.cancelText || "취소";
        const icon = options.icon || "warning";
        const danger = options.danger === true;
        document.dispatchEvent(new CustomEvent("qr:modal-opening"));
        if (!window.Swal) {
            return Promise.resolve(window.confirm([title, text].filter(Boolean).join("\n")));
        }
        return window.Swal.fire({
            title,
            text,
            icon,
            showCancelButton: true,
            focusCancel: true,
            reverseButtons: true,
            confirmButtonText: confirmText,
            cancelButtonText: cancelText,
            buttonsStyling: false,
            customClass: {
                popup: "qr-swal",
                title: "qr-swal-title",
                htmlContainer: "qr-swal-text",
                actions: "qr-swal-actions",
                confirmButton: danger ? "btn btn-danger" : "btn btn-primary",
                cancelButton: "btn btn-outline",
            },
        }).then(result => result.isConfirmed === true);
    }

    function bindConfirms(root = document) {
        root.querySelectorAll("form[data-confirm]").forEach(form => {
            if (form.dataset.confirmBound === "true") {
                return;
            }
            form.dataset.confirmBound = "true";
            form.addEventListener("submit", event => {
                if (form.dataset.confirmAccepted === "true") {
                    delete form.dataset.confirmAccepted;
                    return;
                }
                event.preventDefault();
                confirmAction({
                    title: form.getAttribute("data-confirm") || "계속할까요?",
                    text: form.getAttribute("data-confirm-text") || "",
                    confirmText: form.getAttribute("data-confirm-ok") || "확인",
                    cancelText: form.getAttribute("data-confirm-cancel") || "취소",
                    danger: form.getAttribute("data-confirm-danger") === "true",
                }).then(ok => {
                    if (!ok) {
                        return;
                    }
                    form.dataset.confirmAccepted = "true";
                    if (typeof form.requestSubmit === "function") {
                        form.requestSubmit();
                    } else {
                        form.submit();
                    }
                });
            });
        });
    }

    function showPageMessages(root = document) {
        root.querySelectorAll("[data-toast]").forEach(element => {
            const type = element.getAttribute("data-toast") || "info";
            const icon = type === "danger" ? "error" : type;
            toast(element.textContent, icon);
        });
    }

    function boot() {
        bindConfirms();
        showPageMessages();
    }

    window.QRNotify = {
        toast,
        info: message => toast(message, "info"),
        success: message => toast(message, "success"),
        warning: message => toast(message, "warning"),
        error: message => toast(message, "error"),
        confirm: confirmAction,
    };
    window.alert = message => toast(message, "info");

    if (document.readyState === "loading") {
        document.addEventListener("DOMContentLoaded", boot);
    } else {
        boot();
    }
    document.addEventListener("htmx:afterSwap", event => {
        bindConfirms(event.detail?.target || document);
    });
})();
