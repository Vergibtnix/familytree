(function () {
    const viewport = document.getElementById('viewport');
    const canvas = document.getElementById('canvas');
    if (!viewport || !canvas) return;

    let zoom = 1;
    const apply = () => { canvas.style.zoom = zoom; };

    function center() {
        const focus = canvas.querySelector('.is-focus');
        if (!focus) return;
        const v = viewport.getBoundingClientRect();
        const f = focus.getBoundingClientRect();
        viewport.scrollLeft += (f.left + f.width / 2) - (v.left + v.width / 2);
        viewport.scrollTop  += (f.top  + f.height / 2) - (v.top  + v.height / 2);
    }

    document.getElementById('zoom-in')?.addEventListener('click', () => { zoom = Math.min(1.6, zoom + 0.1); apply(); });
    document.getElementById('zoom-out')?.addEventListener('click', () => { zoom = Math.max(0.4, zoom - 0.1); apply(); });
    document.getElementById('zoom-center')?.addEventListener('click', center);

    document.getElementById('jump')?.addEventListener('change', (e) => {
        if (e.target.value) window.location.href = e.target.value;
    });

    let start = null;
    viewport.addEventListener('pointerdown', (e) => {
        if (e.target.closest('a')) return;
        start = { x: e.clientX, y: e.clientY, left: viewport.scrollLeft, top: viewport.scrollTop };
        viewport.classList.add('dragging');
    });
    window.addEventListener('pointermove', (e) => {
        if (!start) return;
        viewport.scrollLeft = start.left - (e.clientX - start.x);
        viewport.scrollTop  = start.top  - (e.clientY - start.y);
    });
    window.addEventListener('pointerup', () => { start = null; viewport.classList.remove('dragging'); });

    center();
})();