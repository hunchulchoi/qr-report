(function () {
    var form = document.querySelector(".header-search");
    if (!form) {
        return;
    }
    var input = form.querySelector("input[name='q']");
    var list = document.getElementById("global-search-suggest");
    var url = form.getAttribute("data-suggest-url");
    if (!input || !list || !url) {
        return;
    }
    var timer;

    function hide() {
        list.hidden = true;
        list.replaceChildren();
        input.setAttribute("aria-expanded", "false");
    }

    function suggestionText(item) {
        return typeof item === "string" ? item : (item && item.text) || "";
    }

    function show(suggestions) {
        list.replaceChildren();
        if (!suggestions.length) {
            hide();
            return;
        }
        suggestions.forEach(function (item) {
            var text = suggestionText(item);
            var option = document.createElement("button");
            option.type = "button";
            option.className = "header-search-option";
            option.setAttribute("role", "option");
            if (item && item.kindLabel) {
                var badge = document.createElement("span");
                badge.className = "search-match-kind";
                badge.textContent = item.kindLabel;
                option.appendChild(badge);
            }
            var label = document.createElement("span");
            if (item && item.highlightedHtml) {
                label.innerHTML = item.highlightedHtml;
            } else {
                label.textContent = text;
            }
            option.appendChild(label);
            option.addEventListener("click", function () {
                input.value = text;
                hide();
                form.submit();
            });
            list.appendChild(option);
        });
        list.hidden = false;
        input.setAttribute("aria-expanded", "true");
    }

    input.addEventListener("input", function () {
        window.clearTimeout(timer);
        var query = input.value.trim();
        if (!query) {
            hide();
            return;
        }
        timer = window.setTimeout(function () {
            fetch(url + "?q=" + encodeURIComponent(query), { headers: { Accept: "application/json" } })
                .then(function (response) { return response.ok ? response.json() : { suggestions: [] }; })
                .then(function (data) { show(data.suggestions || []); })
                .catch(function () { hide(); });
        }, 180);
    });

    document.addEventListener("click", function (event) {
        if (!form.contains(event.target)) {
            hide();
        }
    });

    input.addEventListener("keydown", function (event) {
        if (event.key === "Escape") {
            hide();
        }
    });
})();
