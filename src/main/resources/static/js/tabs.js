(() => {
    function activate(tab, focus = false) {
        const scope = tab.closest(".tab-scope");
        if (!scope) return;
        const tabs = [...scope.querySelectorAll(':scope > .management-tabs [role="tab"], :scope > .qr-tabs-header [role="tab"]')];
        const panes = [...scope.querySelectorAll(":scope > .tab-pane")];
        tabs.forEach(item => {
            const selected = item === tab;
            item.classList.toggle("active", selected);
            item.setAttribute("aria-selected", String(selected));
            item.tabIndex = selected ? 0 : -1;
        });
        panes.forEach(pane => pane.classList.toggle("active", pane.id === tab.getAttribute("aria-controls")));
        if (focus) tab.focus();
    }

    document.querySelectorAll('.tab-scope [role="tab"]').forEach(tab => {
        tab.addEventListener("click", () => activate(tab));
        tab.addEventListener("keydown", event => {
            const scope = tab.closest(".tab-scope");
            const tabs = [...scope.querySelectorAll('[role="tab"]')];
            const index = tabs.indexOf(tab);
            let next = null;
            if (event.key === "ArrowRight" || event.key === "ArrowDown") next = tabs[(index + 1) % tabs.length];
            if (event.key === "ArrowLeft" || event.key === "ArrowUp") next = tabs[(index - 1 + tabs.length) % tabs.length];
            if (event.key === "Home") next = tabs[0];
            if (event.key === "End") next = tabs[tabs.length - 1];
            if (next) {
                event.preventDefault();
                activate(next, true);
            }
        });
        if (tab.getAttribute("aria-selected") === "true") activate(tab);
    });
})();
