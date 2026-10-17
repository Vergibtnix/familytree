(function () {
    const viewport = document.getElementById('viewport');
    const board = document.getElementById('board');
    const canvas = document.getElementById('canvas');
    if (!viewport || !board || !canvas) return;

    // false = Klick zeigt die Details links, Doppelklick öffnet das Formular
    // true  = schon ein einfacher Klick öffnet das Formular
    const CLICK_OPENS_FORM = false;

    /* ---------- Zoom & Zentrieren ---------- */

    let zoom = 1;
    const applyZoom = () => { canvas.style.zoom = zoom; };

    function centerView() {
        const v = viewport.getBoundingClientRect();
        const b = board.getBoundingClientRect();
        viewport.scrollLeft += (b.left + b.width / 2) - (v.left + v.width / 2);
        viewport.scrollTop = 0;
    }

    document.getElementById('zoom-in')?.addEventListener('click', () => { zoom = Math.min(1.6, zoom + 0.1); applyZoom(); });
    document.getElementById('zoom-out')?.addEventListener('click', () => { zoom = Math.max(0.4, zoom - 0.1); applyZoom(); });
    document.getElementById('zoom-center')?.addEventListener('click', centerView);

    /* ---------- Mit der Maus verschieben ---------- */

    let start = null;
    viewport.addEventListener('pointerdown', (e) => {
        if (e.target.closest('a, button, select')) return;
        start = { x: e.clientX, y: e.clientY, left: viewport.scrollLeft, top: viewport.scrollTop };
        viewport.classList.add('dragging');
    });
    window.addEventListener('pointermove', (e) => {
        if (!start) return;
        viewport.scrollLeft = start.left - (e.clientX - start.x);
        viewport.scrollTop = start.top - (e.clientY - start.y);
    });
    window.addEventListener('pointerup', () => { start = null; viewport.classList.remove('dragging'); });

    /* ---------- Alle Personen des Baums (für Auswahl und Duplikat-Prüfung) ---------- */

    const people = Array.from(board.querySelectorAll('.node')).map((n) => ({
        id: n.dataset.id,
        name: n.dataset.fullname || '',
        first: n.dataset.first || '',
        last: n.dataset.last || '',
        birth: n.dataset.birth || '',
        gender: n.dataset.gender || 'other',
        life: n.dataset.life || '',
        father: n.dataset.fatherId || '',
        mother: n.dataset.motherId || ''
    }));
    const personById = new Map(people.map((p) => [p.id, p]));

    /* ---------- Person auswählen: Details links ohne Neuladen ---------- */

    const panelBody = document.getElementById('panel-body');
    const panelUrl = board.dataset.panelUrl;

    function nodeOf(id) {
        return board.querySelector('.node[data-id="' + id + '"]');
    }

    function flash(card) {
        card.classList.remove('flash');
        void card.offsetWidth;
        card.classList.add('flash');
    }

    async function selectPerson(id, scroll) {
        const node = nodeOf(id);
        if (!node) return;

        try {
            const res = await fetch(panelUrl.replace('PID', id), { headers: { 'X-Requested-With': 'fetch' } });
            if (!res.ok) return;
            panelBody.innerHTML = await res.text();
        } catch (err) {
            return;
        }

        board.querySelectorAll('.person-card.selected').forEach((c) => c.classList.remove('selected'));
        const card = node.querySelector('.person-card');
        card.classList.add('selected');
        if (scroll) {
            node.scrollIntoView({ block: 'center', inline: 'center', behavior: 'smooth' });
            flash(card);
        }
        history.replaceState(null, '', '?selected=' + id);
    }

    document.getElementById('jump')?.addEventListener('change', (e) => {
        const id = e.target.value;
        e.target.value = '';
        if (id) selectPerson(id, true);
    });

    board.addEventListener('dblclick', (e) => {
        const card = e.target.closest('.person-card');
        if (card) window.location.href = card.href;
    });

    /* ---------- Menü an jeder Karte + Buttons in der Leiste ---------- */

    const menu = document.getElementById('add-menu');
    let current = null;

    function contextOf(el) {
        const c = el.closest('[data-person]');
        return {
            person: c.dataset.person,
            name: c.dataset.name,
            lastname: c.dataset.lastname || ''
        };
    }

    function closeMenu() { if (menu) menu.hidden = true; }

    function setItem(id, enabled, label, hint) {
        const item = document.getElementById(id);
        item.disabled = !enabled;
        item.textContent = enabled ? label : label + ' (' + hint + ')';
    }

    function openMenu(btn) {
        const hasFather = btn.dataset.hasFather === 'true';
        const hasMother = btn.dataset.hasMother === 'true';
        current = contextOf(btn);

        document.getElementById('menu-title').textContent = 'Hinzufügen zu ' + current.name;
        menu.querySelector('[data-rel=FATHER]').hidden = hasFather;
        menu.querySelector('[data-rel=MOTHER]').hidden = hasMother;

        setItem('menu-sibling', hasFather || hasMother, 'Bruder oder Schwester', 'zuerst einen Elternteil hinzufügen');
        setItem('menu-stepmother', hasFather, 'Stiefmutter', 'zuerst einen Vater hinzufügen');
        setItem('menu-stepfather', hasMother, 'Stiefvater', 'zuerst eine Mutter hinzufügen');

        menu.hidden = false;
        const r = btn.getBoundingClientRect();
        const w = menu.offsetWidth;
        const h = menu.offsetHeight;
        menu.style.left = Math.max(8, Math.min(r.left, window.innerWidth - w - 8)) + 'px';
        menu.style.top = Math.max(8, Math.min(r.bottom + 6, window.innerHeight - h - 8)) + 'px';
    }

    document.addEventListener('click', (e) => {
        const plus = e.target.closest('.add-btn');
        if (plus) {
            e.preventDefault();
            openMenu(plus);
            return;
        }

        const item = e.target.closest('.menu-item');
        if (item && menu && menu.contains(item)) {
            if (item.disabled || !current) return;
            closeMenu();
            openDialog(item.dataset.rel, current);
            return;
        }

        const panelAdd = e.target.closest('[data-add]');
        if (panelAdd) {
            e.preventDefault();
            openDialog(panelAdd.dataset.add, contextOf(panelAdd));
            return;
        }

        const link = e.target.closest('[data-select]');
        if (link) {
            e.preventDefault();
            selectPerson(link.dataset.select, true);
            return;
        }

        const card = e.target.closest('.person-card');
        if (card && board.contains(card)) {
            if (CLICK_OPENS_FORM) return;
            e.preventDefault();
            if (e.detail > 1) return;
            selectPerson(card.closest('.node').dataset.id, false);
            return;
        }

        if (menu && !menu.hidden && !menu.contains(e.target)) closeMenu();
    });

    document.addEventListener('keydown', (e) => { if (e.key === 'Escape') closeMenu(); });
    viewport.addEventListener('scroll', closeMenu);

    /* ---------- Popup: neue Person ODER vorhandene Person ---------- */

    const dialog = document.getElementById('add-dialog');
    const form = document.getElementById('add-form');
    if (!dialog || !form) { centerView(); return; }

    const actionTemplate = form.getAttribute('action');

    const titles = {
        FATHER: 'Vater', MOTHER: 'Mutter', PARTNER: 'Partner', CHILD: 'Kind',
        SIBLING: 'Bruder oder Schwester', STEPMOTHER: 'Stiefmutter', STEPFATHER: 'Stiefvater'
    };
    const defaultGender = { FATHER: 'MALE', MOTHER: 'FEMALE', STEPFATHER: 'MALE', STEPMOTHER: 'FEMALE' };
    const takesLastName = ['FATHER', 'CHILD', 'SIBLING'];
    const takesType = ['PARTNER', 'STEPMOTHER', 'STEPFATHER'];

    const el = {
        title: document.getElementById('add-title'),
        relation: document.getElementById('add-relation'),
        segNew: document.getElementById('seg-new'),
        segExisting: document.getElementById('seg-existing'),
        boxNew: document.getElementById('mode-new'),
        boxExisting: document.getElementById('mode-existing'),
        select: document.getElementById('existing-select'),
        first: document.getElementById('add-first'),
        last: document.getElementById('add-last'),
        birth: document.getElementById('add-birth'),
        ptype: document.getElementById('add-partner-type'),
        dupBox: document.getElementById('dup-warning'),
        dupText: document.getElementById('dup-text'),
        dupUse: document.getElementById('dup-use'),
        dupForce: document.getElementById('dup-force')
    };

    let mode = 'new';
    let dialogCtx = null;
    let dialogRel = null;
    let duplicate = null;

    const norm = (s) => (s || '').trim().toLowerCase();
    const byName = (a, b) => a.name.localeCompare(b.name, 'de');

    /** Welche vorhandenen Personen passen zur gewählten Beziehung? */
    function candidatesFor(relation, ctx) {
        const me = personById.get(ctx.person);
        return people.filter((p) => {
            if (p.id === ctx.person) return false;
            if ((relation === 'FATHER' || relation === 'STEPFATHER') && p.gender === 'female') return false;
            if ((relation === 'MOTHER' || relation === 'STEPMOTHER') && p.gender === 'male') return false;
            if (me && ['STEPFATHER', 'STEPMOTHER', 'SIBLING', 'CHILD'].includes(relation)
                && (p.id === me.father || p.id === me.mother)) return false;
            return true;
        }).sort(byName);
    }

    function fillSelect(list) {
        el.select.innerHTML = '';
        const first = document.createElement('option');
        first.value = '';
        first.textContent = 'Bitte eine Person wählen';
        el.select.appendChild(first);
        list.forEach((p) => {
            const o = document.createElement('option');
            o.value = p.id;
            o.textContent = p.life ? p.name + '  ' + p.life : p.name;
            el.select.appendChild(o);
        });
    }

    function setMode(m) {
        mode = m;
        el.segNew.classList.toggle('active', m === 'new');
        el.segExisting.classList.toggle('active', m === 'existing');

        el.boxNew.hidden = m !== 'new';
        el.boxNew.disabled = m !== 'new';
        el.boxExisting.hidden = m !== 'existing';
        el.boxExisting.disabled = m !== 'existing';

        if (m === 'new') el.first.focus();
        else el.select.focus();
    }

    function updateDuplicate() {
        duplicate = null;
        const first = norm(el.first.value);
        if (mode === 'new' && first) {
            const last = norm(el.last.value);
            const birth = el.birth.value;
            duplicate = people.find((p) =>
                norm(p.first) === first && norm(p.last) === last
                && (!birth || !p.birth || p.birth === birth)) || null;
        }
        if (duplicate) {
            el.dupText.textContent = 'Es gibt bereits „' + duplicate.name + '“'
                + (duplicate.life ? ' (' + duplicate.life + ')' : '') + '.';
            el.dupBox.hidden = false;
        } else {
            el.dupBox.hidden = true;
            el.dupForce.checked = false;
        }
        el.dupBox.classList.remove('attention');
    }

    function openDialog(relation, ctx) {
        dialogCtx = ctx;
        dialogRel = relation;

        form.reset();
        form.setAttribute('action', actionTemplate.replace('PID', ctx.person));
        el.relation.value = relation;
        el.title.textContent = titles[relation] + ' von ' + ctx.name + ' hinzufügen';

        const gender = defaultGender[relation] || 'OTHER';
        form.querySelector('input[name=gender][value=' + gender + ']').checked = true;

        el.last.value = takesLastName.includes(relation) ? ctx.lastname : '';
        el.ptype.hidden = !takesType.includes(relation);

        const list = candidatesFor(relation, ctx);
        fillSelect(list);
        el.segExisting.disabled = list.length === 0;
        el.segExisting.textContent = list.length
            ? 'Vorhandene Person (' + list.length + ')'
            : 'Vorhandene Person (keine passende)';

        duplicate = null;
        el.dupBox.hidden = true;
        setMode('new');
        dialog.showModal();
        el.first.focus();
    }

    el.segNew.addEventListener('click', () => setMode('new'));
    el.segExisting.addEventListener('click', () => { if (!el.segExisting.disabled) setMode('existing'); });

    [el.first, el.last, el.birth].forEach((input) => input.addEventListener('input', updateDuplicate));

    el.dupUse.addEventListener('click', () => {
        if (!duplicate) return;
        const wanted = duplicate.id;
        const known = Array.from(el.select.options).some((o) => o.value === wanted);
        if (!known) {
            el.dupText.textContent = '„' + duplicate.name + '“ passt nicht zu dieser Beziehung. '
                + 'Wähle sie unter „Vorhandene Person“ mit einer anderen Beziehung oder lege sie trotzdem neu an.';
            return;
        }
        setMode('existing');
        el.select.value = wanted;
    });

    form.addEventListener('submit', (e) => {
        if (mode === 'new' && duplicate && !el.dupForce.checked) {
            e.preventDefault();
            el.dupBox.classList.add('attention');
            el.dupForce.focus();
        }
    });

    document.getElementById('add-cancel')?.addEventListener('click', () => dialog.close());

    /* ---------- Startposition ---------- */

    const selected = board.querySelector('.person-card.selected');
    if (selected) {
        selected.closest('.node').scrollIntoView({ block: 'center', inline: 'center' });
    } else {
        centerView();
    }
})();