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

    function show(suggestions) {
        list.replaceChildren();
        if (!suggestions.length) {
            hide();
            return;
        }
        suggestions.forEach(function (text) {
            var option = document.createElement("button");
            option.type = "button";
            option.className = "header-search-option";
            option.setAttribute("role", "option");
            option.textContent = text;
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
