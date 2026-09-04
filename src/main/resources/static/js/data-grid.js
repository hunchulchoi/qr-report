(() => {
    const collator = new Intl.Collator("ko", { numeric: true, sensitivity: "base" });
    const actionHeaders = new Set(["관리", "보기", "다운로드"]);
    let xlsxPromise;

    function loadXlsx() {
        if (window.XLSX) return Promise.resolve(window.XLSX);
        if (xlsxPromise) return xlsxPromise;
        xlsxPromise = new Promise((resolve, reject) => {
            const script = document.createElement("script");
            script.src = "https://cdn.jsdelivr.net/npm/xlsx@0.18.5/dist/xlsx.full.min.js";
            script.async = true;
            script.onload = () => window.XLSX ? resolve(window.XLSX) : reject(new Error("XLSX unavailable"));
            script.onerror = () => reject(new Error("XLSX failed to load"));
            document.head.append(script);
        }).catch(error => {
            xlsxPromise = undefined;
            throw error;
        });
        return xlsxPromise;
    }

    function initializeGrid(table) {
        if (table.dataset.gridReady === "true" || !table.tHead || !table.tBodies.length) return;
        table.dataset.gridReady = "true";

        const body = table.tBodies[0];
        const originalRows = [...body.rows];
        const dataRows = originalRows.filter(row => !row.querySelector("td[colspan]"));
        if (!dataRows.length) return;
        dataRows.forEach(row => {
            const statusCell = row.querySelector('[data-label="상태"]');
            row.classList.toggle("is-inactive", statusCell?.textContent.trim() === "INACTIVE");
        });

        const caption = table.caption?.textContent.trim() || "목록";
        const existingGrid = table.closest(".data-grid");
        const grid = existingGrid || document.createElement("section");
        grid.className = "data-grid";
        grid.setAttribute("aria-label", caption);
        const suggestId = `data-grid-suggest-${Math.random().toString(36).slice(2, 10)}`;

        const toolbar = document.createElement("div");
        toolbar.className = "data-grid-toolbar";
        toolbar.innerHTML = `
            <label class="data-grid-search">
                <span>목록 검색</span>
                <input type="search" placeholder="표 안에서 검색" autocomplete="off" role="combobox" aria-autocomplete="list" aria-expanded="false" aria-controls="${suggestId}">
                <div id="${suggestId}" class="header-search-suggest data-grid-suggest" hidden role="listbox"></div>
            </label>
            <div class="data-grid-summary" role="status" aria-live="polite"></div>
            <div class="data-grid-actions">
                <button class="btn btn-outline data-grid-export" type="button"><iconify-icon icon="vscode-icons:file-type-excel" aria-hidden="true"></iconify-icon>엑셀 저장</button>
                <button class="btn btn-outline data-grid-reset" type="button"><iconify-icon icon="solar:restart-linear" aria-hidden="true"></iconify-icon>초기화</button>
            </div>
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
        const suggestList = toolbar.querySelector(".data-grid-suggest");
        const summary = toolbar.querySelector(".data-grid-summary");
        const exportButton = toolbar.querySelector(".data-grid-export");
        const reset = toolbar.querySelector(".data-grid-reset");
        if (table.dataset.gridCompact === "true") {
            toolbar.querySelector(".data-grid-actions").remove();
            toolbar.classList.add("is-compact");
        }
        const headers = [...table.tHead.rows[0].cells];
        let sortIndex = -1;
        let sortDirection = "none";
        let activeSuggestionIndex = -1;

        const emptyRow = document.createElement("tr");
        emptyRow.className = "data-grid-empty";
        const emptyCell = document.createElement("td");
        emptyCell.colSpan = headers.length;
        emptyCell.textContent = "검색 결과가 없습니다.";
        emptyRow.append(emptyCell);

        function queryTokens(query) {
            return query.trim().toLocaleLowerCase("ko").split(/\s+/).filter(Boolean);
        }

        function textMatches(text, query) {
            const haystack = text.toLocaleLowerCase("ko");
            const tokens = queryTokens(query);
            return tokens.length === 0 || tokens.every(token => haystack.includes(token));
        }

        function update() {
            const query = input.value.trim();
            const visible = dataRows.filter(row => textMatches(row.textContent, query));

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
            dataRows.forEach(row => row.classList.remove("is-striped"));
            visible.forEach((row, index) => {
                row.classList.toggle("is-striped", index % 2 === 1);
                body.append(row);
            });
            emptyRow.remove();
            if (!visible.length) body.append(emptyRow);
            summary.textContent = `전체 ${dataRows.length}건 중 ${visible.length}건`;
        }

        function escapeHtml(value) {
            return value.replace(/[&<>"]/g, char => ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", "\"": "&quot;" }[char]));
        }

        function highlightText(text, query) {
            const tokens = query.trim().split(/\s+/).filter(Boolean);
            if (!tokens.length) {
                return escapeHtml(text);
            }
            const lower = text.toLocaleLowerCase("ko");
            const ranges = [];
            tokens.forEach(token => {
                const needle = token.toLocaleLowerCase("ko");
                let from = 0;
                while (from <= lower.length - needle.length) {
                    const index = lower.indexOf(needle, from);
                    if (index < 0) break;
                    ranges.push([index, index + needle.length]);
                    from = index + needle.length;
                }
            });
            ranges.sort((left, right) => left[0] - right[0]);
            const merged = [];
            ranges.forEach(range => {
                const last = merged[merged.length - 1];
                if (last && range[0] <= last[1]) {
                    last[1] = Math.max(last[1], range[1]);
                } else {
                    merged.push(range);
                }
            });
            if (!merged.length) {
                return escapeHtml(text);
            }
            let html = "";
            let cursor = 0;
            merged.forEach(([start, end]) => {
                html += escapeHtml(text.slice(cursor, start));
                html += "<mark>" + escapeHtml(text.slice(start, end)) + "</mark>";
                cursor = end;
            });
            return html + escapeHtml(text.slice(cursor));
        }

        function headerLabel(header) {
            return header.textContent.replace(/[↕↑↓]/g, "").trim();
        }

        function kindFromHeader(label) {
            if (label.includes("보고서")) return "보고서";
            if (label.includes("제품")) return "제품";
            if (label.includes("시험")) return "시험";
            if (label.includes("고객사")) return "고객사";
            return "목록";
        }

        function cellByLabel(row, needle) {
            const match = [...row.cells].find(cell => (cell.getAttribute("data-label") || "").includes(needle));
            if (match) {
                return match.textContent.trim();
            }
            const index = headers.findIndex(header => headerLabel(header).includes(needle));
            return index < 0 ? "" : (row.cells[index]?.textContent.trim() || "");
        }

        function reportSuggestion(row, query) {
            const reportNumber = cellByLabel(row, "보고서");
            const display = [reportNumber, cellByLabel(row, "제품"), cellByLabel(row, "시험")]
                .filter(Boolean)
                .join(" · ");
            return {
                text: reportNumber,
                kindLabel: "보고서",
                highlightedHtml: highlightText(display, query)
            };
        }

        function localSuggestions(query) {
            const seen = new Set();
            const items = [];
            dataRows.forEach(row => {
                let productMatched = false;
                headers.forEach((header, index) => {
                    const label = headerLabel(header);
                    if (!label || actionHeaders.has(label)) return;
                    const text = row.cells[index]?.textContent.trim() || "";
                    if (!text) return;
                    if (label.includes("제품") && textMatches(text, query)) productMatched = true;
                    if (seen.has(text) || !textMatches(text, query)) return;
                    if (label.includes("보고서")) {
                        seen.add(text);
                        items.push(reportSuggestion(row, query));
                        return;
                    }
                    seen.add(text);
                    items.push({
                        text,
                        kindLabel: kindFromHeader(label),
                        highlightedHtml: highlightText(text, query)
                    });
                });
                const reportNumber = cellByLabel(row, "보고서");
                if (productMatched && reportNumber && !seen.has(reportNumber)) {
                    seen.add(reportNumber);
                    items.push(reportSuggestion(row, query));
                }
            });
            return items;
        }

        function mergeSuggestions(remote, local) {
            const seen = new Set();
            const merged = [];
            [...remote, ...local].forEach(item => {
                const text = typeof item === "string" ? item : item?.text;
                if (!text || seen.has(text) || merged.length >= 8) return;
                seen.add(text);
                merged.push(typeof item === "string" ? { text, highlightedHtml: highlightText(text, input.value) } : item);
            });
            return merged;
        }

        function hideSuggest() {
            suggestList.hidden = true;
            suggestList.replaceChildren();
            input.setAttribute("aria-expanded", "false");
            input.removeAttribute("aria-activedescendant");
            activeSuggestionIndex = -1;
        }

        function selectSuggestion(index) {
            const options = [...suggestList.querySelectorAll('[role="option"]')];
            if (!options.length) return;
            activeSuggestionIndex = (index + options.length) % options.length;
            options.forEach((option, optionIndex) => {
                option.setAttribute("aria-selected", String(optionIndex === activeSuggestionIndex));
            });
            const active = options[activeSuggestionIndex];
            input.setAttribute("aria-activedescendant", active.id);
            active.scrollIntoView({ block: "nearest" });
        }

        function showSuggest(items) {
            suggestList.replaceChildren();
            if (!items.length) {
                hideSuggest();
                return;
            }
            items.forEach((item, index) => {
                const text = item.text;
                const option = document.createElement("button");
                option.type = "button";
                option.className = "header-search-option";
                option.setAttribute("role", "option");
                option.id = `${suggestId}-option-${index}`;
                option.setAttribute("aria-selected", "false");
                if (item.kindLabel) {
                    const badge = document.createElement("span");
                    badge.className = "search-match-kind";
                    badge.textContent = item.kindLabel;
                    option.append(badge);
                }
                const label = document.createElement("span");
                label.innerHTML = item.highlightedHtml || escapeHtml(text);
                option.append(label);
                option.addEventListener("click", () => {
                    input.value = text;
                    hideSuggest();
                    update();
                    input.focus();
                });
                suggestList.append(option);
            });
            suggestList.hidden = false;
            input.setAttribute("aria-expanded", "true");
        }

        let suggestTimer = 0;
        let suggestSeq = 0;

        function scheduleSuggest() {
            const query = input.value.trim();
            window.clearTimeout(suggestTimer);
            if (!query) {
                hideSuggest();
                return;
            }
            const local = localSuggestions(query);
            showSuggest(local);
            const url = document.querySelector(".header-search")?.getAttribute("data-suggest-url");
            if (!url) {
                return;
            }
            const seq = ++suggestSeq;
            suggestTimer = window.setTimeout(() => {
                fetch(url + "?q=" + encodeURIComponent(query), { headers: { Accept: "application/json" } })
                    .then(response => response.ok ? response.json() : { suggestions: [] })
                    .then(data => {
                        if (seq !== suggestSeq || input.value.trim() !== query) return;
                        showSuggest(mergeSuggestions(data.suggestions || [], localSuggestions(query)));
                    })
                    .catch(() => {
                        if (seq === suggestSeq) showSuggest(localSuggestions(query));
                    });
            }, 180);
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

        input.addEventListener("input", () => {
            update();
            scheduleSuggest();
        });
        input.addEventListener("keydown", event => {
            if (event.key === "Escape") {
                hideSuggest();
            } else if (!suggestList.hidden && event.key === "ArrowDown") {
                event.preventDefault();
                selectSuggestion(activeSuggestionIndex + 1);
            } else if (!suggestList.hidden && event.key === "ArrowUp") {
                event.preventDefault();
                selectSuggestion(activeSuggestionIndex - 1);
            } else if (!suggestList.hidden && event.key === "Enter" && activeSuggestionIndex >= 0) {
                event.preventDefault();
                suggestList.querySelectorAll('[role="option"]')[activeSuggestionIndex]?.click();
            }
        });
        document.addEventListener("click", event => {
            if (!toolbar.querySelector(".data-grid-search").contains(event.target)) {
                hideSuggest();
            }
        });
        exportButton.addEventListener("click", async () => {
            exportButton.disabled = true;
            exportButton.setAttribute("aria-busy", "true");
            try {
                await loadXlsx();
            } catch (error) {
                summary.textContent = "엑셀 모듈을 불러오지 못했습니다. 새로고침 후 다시 시도하세요.";
                window.QRNotify?.error("엑셀 모듈을 불러오지 못했습니다. 새로고침 후 다시 시도하세요.");
                return;
            } finally {
                exportButton.disabled = false;
                exportButton.removeAttribute("aria-busy");
            }
            const exportColumns = headers
                .map((header, index) => ({ label: header.textContent.replace(/[↕↑↓]/g, "").trim(), index }))
                .filter(column => column.label && !actionHeaders.has(column.label));
            const visibleRows = dataRows.filter(row => !row.hidden);
            const values = [
                exportColumns.map(column => column.label),
                ...visibleRows.map(row => exportColumns.map(column => row.cells[column.index]?.textContent.trim() || ""))
            ];
            const worksheet = window.XLSX.utils.aoa_to_sheet(values);
            worksheet["!cols"] = exportColumns.map((column, index) => ({
                wch: Math.min(50, Math.max(column.label.length + 2, ...values.slice(1).map(row => String(row[index] || "").length + 2)))
            }));
            const workbook = window.XLSX.utils.book_new();
            window.XLSX.utils.book_append_sheet(workbook, worksheet, "목록");
            const safeName = caption.replace(/[\\/:*?"<>|]/g, "-").replace(/\s+/g, "-") || "목록";
            window.XLSX.writeFile(workbook, `${safeName}.xlsx`);
            window.QRNotify?.success("엑셀 파일을 저장했습니다.");
        });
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
            hideSuggest();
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
