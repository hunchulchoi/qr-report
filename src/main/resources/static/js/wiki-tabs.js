(() => {
    const workspace = document.querySelector('[data-wiki-workspace]');
    if (!workspace) return;

    const tablist = workspace.querySelector('[role="tablist"]');
    const status = workspace.querySelector('#wiki-tab-status');
    const maxTabs = Number(workspace.dataset.maxTabs || 5);
    const documentButtons = [...document.querySelectorAll('[data-wiki-document]')];

    function tabItems() {
        return [...tablist.querySelectorAll('[data-wiki-tab-item]')];
    }

    function tabs() {
        return tabItems().map(item => item.querySelector('[role="tab"]'));
    }

    function announce(message, type = 'info') {
        if (status) status.textContent = message;
        if (window.QRNotify) window.QRNotify.toast(message, type);
    }

    function activate(documentId, focus = false) {
        tabs().forEach(tab => {
            const selected = tab.getAttribute('aria-controls') === documentId;
            tab.setAttribute('aria-selected', String(selected));
            tab.tabIndex = selected ? 0 : -1;
            if (selected && focus) tab.focus();
        });
        workspace.querySelectorAll('[role="tabpanel"]').forEach(panel => {
            panel.hidden = panel.id !== documentId;
        });
        documentButtons.forEach(button => {
            if (button.dataset.wikiDocument === documentId) button.setAttribute('aria-current', 'page');
            else button.removeAttribute('aria-current');
        });
    }

    function createTab(documentId, label) {
        const item = document.createElement('div');
        item.className = 'wiki-tab-item';
        item.dataset.wikiTabItem = documentId;

        const tab = document.createElement('button');
        tab.type = 'button';
        tab.id = `wiki-tab-${documentId}`;
        tab.setAttribute('role', 'tab');
        tab.setAttribute('aria-selected', 'false');
        tab.setAttribute('aria-controls', documentId);
        tab.tabIndex = -1;
        tab.textContent = label;

        const close = document.createElement('button');
        close.type = 'button';
        close.className = 'wiki-tab-close';
        close.dataset.wikiClose = documentId;
        close.setAttribute('aria-label', `${label} 닫기`);
        close.innerHTML = '<iconify-icon icon="solar:close-circle-linear" aria-hidden="true"></iconify-icon>';

        item.append(tab, close);
        tablist.appendChild(item);
        const panel = document.getElementById(documentId);
        if (panel) panel.setAttribute('aria-labelledby', tab.id);
        return tab;
    }

    function openDocument(button) {
        const documentId = button.dataset.wikiDocument;
        const existing = tablist.querySelector(`[role="tab"][aria-controls="${documentId}"]`);
        if (existing) {
            activate(documentId, true);
            return;
        }
        if (tabItems().length >= maxTabs) {
            announce(`문서는 최대 ${maxTabs}개까지 열 수 있습니다. 사용하지 않는 탭을 닫고 다시 선택해 주세요.`, 'warning');
            return;
        }
        const tab = createTab(documentId, button.textContent.trim());
        activate(documentId);
        tab.focus();
    }

    function closeDocument(closeButton) {
        const items = tabItems();
        if (items.length === 1) {
            announce('문서는 하나 이상 열어 두어야 합니다.', 'info');
            return;
        }
        const item = closeButton.closest('[data-wiki-tab-item]');
        const wasSelected = item.querySelector('[role="tab"]').getAttribute('aria-selected') === 'true';
        const containedFocus = item.contains(document.activeElement);
        const activeTab = tabs().find(tab => tab.getAttribute('aria-selected') === 'true');
        const index = items.indexOf(item);
        const panel = document.getElementById(item.dataset.wikiTabItem);
        item.remove();
        if (panel) panel.removeAttribute('aria-labelledby');
        if (wasSelected) {
            const remaining = tabItems();
            const nextItem = remaining[Math.min(index, remaining.length - 1)];
            activate(nextItem.dataset.wikiTabItem, true);
        } else if (containedFocus && activeTab) {
            activeTab.focus();
        }
    }

    documentButtons.forEach(button => button.addEventListener('click', () => openDocument(button)));
    tablist.addEventListener('click', event => {
        const close = event.target.closest('[data-wiki-close]');
        if (close) {
            closeDocument(close);
            return;
        }
        const tab = event.target.closest('[role="tab"]');
        if (tab) activate(tab.getAttribute('aria-controls'));
    });
    tablist.addEventListener('keydown', event => {
        const tab = event.target.closest('[role="tab"]');
        if (!tab) return;
        const openTabs = tabs();
        const index = openTabs.indexOf(tab);
        let next;
        if (event.key === 'ArrowRight') next = openTabs[(index + 1) % openTabs.length];
        if (event.key === 'ArrowLeft') next = openTabs[(index - 1 + openTabs.length) % openTabs.length];
        if (event.key === 'Home') next = openTabs[0];
        if (event.key === 'End') next = openTabs[openTabs.length - 1];
        if (!next) return;
        event.preventDefault();
        activate(next.getAttribute('aria-controls'), true);
    });

    const initial = tabs().find(tab => tab.getAttribute('aria-selected') === 'true') || tabs()[0];
    if (initial) activate(initial.getAttribute('aria-controls'));
})();
