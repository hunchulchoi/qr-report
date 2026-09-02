(() => {
    const collator = new Intl.Collator("ko", { numeric: true, sensitivity: "base" });
    const actionHeaders = new Set(["관리", "보기", "다운로드"]);

    function initializeGrid(table) {
        if (table.dataset.gridReady === "true" || !table.tHead || !table.tBodies.length) return;
        table.dataset.gridReady = "true";

        const body = table.tBodies[0];
        const originalRows = [...body.rows];
        const dataRows = originalRows.filter(row => !row.querySelector("td[colspan]"));
        if (!dataRows.length) return;

        const caption = table.caption?.textContent.trim() || "목록";
        const existingGrid = table.closest(".data-grid");
        const grid = existingGrid || document.createElement("section");
        grid.className = "data-grid";
        grid.setAttribute("aria-label", caption);

        const toolbar = document.createElement("div");
        toolbar.className = "data-grid-toolbar";
        toolbar.innerHTML = `
            <label class="data-grid-search">
                <span>목록 검색</span>
                <input type="search" placeholder="표 안에서 검색" autocomplete="off">
            </label>
            <div class="data-grid-summary" role="status" aria-live="polite"></div>
            <button class="btn btn-outline data-grid-reset" type="button"><iconify-icon icon="solar:restart-linear" aria-hidden="true"></iconify-icon>초기화</button>
        `;

        const currentParent = table.parentElement;
        let scroll;
        if (existingGrid) {
            existingGrid.querySelector(":scope > .data-grid-toolbar")?.remove();
            scroll = currentParent;
        } else if (currentParent?.classList.contains("table-scroll")) {
            scroll = currentParent;
            currentParent.before(grid);
        } else {
            scroll = document.createElement("div");
            scroll.className = "table-scroll";
            table.before(grid);
            scroll.append(table);
        }
        if (existingGrid) grid.prepend(toolbar);
        else grid.append(toolbar, scroll);

        const input = toolbar.querySelector("input");
        const summary = toolbar.querySelector(".data-grid-summary");
        const reset = toolbar.querySelector(".data-grid-reset");
        const headers = [...table.tHead.rows[0].cells];
        let sortIndex = -1;
        let sortDirection = "none";

        const emptyRow = document.createElement("tr");
        emptyRow.className = "data-grid-empty";
        const emptyCell = document.createElement("td");
        emptyCell.colSpan = headers.length;
        emptyCell.textContent = "검색 결과가 없습니다.";
        emptyRow.append(emptyCell);

        function update() {
            const query = input.value.trim().toLocaleLowerCase("ko");
            const visible = dataRows.filter(row =>
                !query || row.textContent.toLocaleLowerCase("ko").includes(query)
            );

            if (sortIndex >= 0) {
                visible.sort((a, b) => {
                    const left = a.cells[sortIndex]?.textContent.trim() || "";
                    const right = b.cells[sortIndex]?.textContent.trim() || "";
                    const result = collator.compare(left, right);
                    return sortDirection === "ascending" ? result : -result;
                });
            } else {
                visible.sort((a, b) => originalRows.indexOf(a) - originalRows.indexOf(b));
            }

            dataRows.forEach(row => row.hidden = !visible.includes(row));
            visible.forEach(row => body.append(row));
            emptyRow.remove();
            if (!visible.length) body.append(emptyRow);
            summary.textContent = `전체 ${dataRows.length}건 중 ${visible.length}건`;
        }

        headers.forEach((header, index) => {
            const label = header.textContent.trim();
            if (!label || actionHeaders.has(label)) return;
            const button = document.createElement("button");
            button.className = "data-grid-sort";
            button.type = "button";
            button.innerHTML = `<span>${label}</span><span class="sort-indicator" aria-hidden="true">↕</span>`;
            header.textContent = "";
            header.append(button);
            header.setAttribute("aria-sort", "none");
            button.setAttribute("aria-label", `${label} 열 정렬`);
            button.addEventListener("click", () => {
                const nextDirection = sortIndex === index && sortDirection === "ascending" ? "descending" : "ascending";
                headers.forEach(item => item.setAttribute("aria-sort", "none"));
                headers.forEach(item => {
                    const indicator = item.querySelector(".sort-indicator");
                    if (indicator) indicator.textContent = "↕";
                });
                sortIndex = index;
                sortDirection = nextDirection;
                header.setAttribute("aria-sort", nextDirection);
                button.querySelector(".sort-indicator").textContent = nextDirection === "ascending" ? "↑" : "↓";
                update();
            });
        });

        input.addEventListener("input", update);
        reset.addEventListener("click", () => {
            input.value = "";
            sortIndex = -1;
            sortDirection = "none";
            headers.forEach(header => header.setAttribute("aria-sort", "none"));
            headers.forEach(header => {
                const indicator = header.querySelector(".sort-indicator");
                if (indicator) indicator.textContent = "↕";
            });
            update();
            input.focus();
        });
        update();
    }

    function initializeAll(root = document) {
        root.querySelectorAll("table.responsive-table").forEach(initializeGrid);
    }

    document.addEventListener("DOMContentLoaded", () => initializeAll());
    document.addEventListener("htmx:afterSwap", event => initializeAll(event.detail.target.parentElement || document));
})();
