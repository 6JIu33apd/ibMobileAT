const form = document.querySelector('form');
const rows = form.querySelectorAll('.row');
const {search, epic, feature, env, selectVisible} = form.elements;
const filters = [env, epic, feature];

function refresh(event) {
    const allowed = new Set([...form.querySelectorAll('[data-feature]')]
        .filter(group => !epic.value || group.closest('[data-epic]').dataset.epic === epic.value)
        .map(group => group.dataset.feature));
    for (const option of feature.options) option.hidden = option.disabled = !!option.value && !allowed.has(option.value);
    if (feature.selectedOptions[0]?.disabled) feature.value = '';

    const select = event?.target === selectVisible;
    const counts = {dev: 0, preprod: 0, prod: 0};
    const query = search.value.trim().toLowerCase();

    for (const row of rows) {
        const box = row.control;
        const target = row.dataset.env;
        row.hidden = !`${row.textContent} ${row.dataset.class}`.toLowerCase().includes(query)
            || filters.some(({id, value}) => value && row.closest(`[data-${id}]`).dataset[id] !== value);
        box.disabled = target !== 'dev' && !form.elements[target].checked;
        box.checked = !box.disabled && (box.checked || (select && !row.hidden));
        if (box.checked) counts[target]++;
    }
    form.querySelector('output').textContent = `Выбрано ${counts.dev + counts.preprod + counts.prod} · dev ${counts.dev} · preprod ${counts.preprod} · prod ${counts.prod}`;
    form.querySelector('button[type=submit]').disabled =
        !form.elements.name.value.trim() || !Object.values(counts).some(Boolean);
}

form.addEventListener('input', refresh);
selectVisible.addEventListener('click', refresh);
refresh();