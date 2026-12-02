document.body.addEventListener('htmx:configRequest', function (event) {
    const token = document.querySelector('meta[name="_csrf"]')?.content;
    const header = document.querySelector('meta[name="_csrf_header"]')?.content;
    if (token && header) {
        event.detail.headers[header] = token;
    }
});

htmx.config.responseHandling = [
    {code: '204', swap: false},
    {code: '[23]..', swap: true},
    {code: '[45]..', swap: true, error: true}
];

document.addEventListener('click', function (event) {
    const button = event.target.closest('[data-add-indicator]');
    if (!button) {
        return;
    }
    const rows = document.getElementById('newIndicatorRows');
    const source = rows.querySelector('.indicator-row');
    const rowIndex = rows.querySelectorAll('.indicator-row').length;
    const clone = source.cloneNode(true);
    clone.dataset.row = rowIndex;
    clone.querySelectorAll('input, select').forEach(function (field) {
        if (field.name.startsWith('params.')) {
            field.name = field.name.replace(/^params\.\d+\./, 'params.' + rowIndex + '.');
        }
    });
    clone.querySelectorAll('input').forEach(function (input) {
        input.value = input.defaultValue;
    });
    clone.querySelectorAll('select').forEach(function (select) {
        let hasDefaultSelectedOption = false;
        select.querySelectorAll('option').forEach(function (option) {
            option.selected = option.defaultSelected;
            hasDefaultSelectedOption ||= option.defaultSelected;
        });
        if (!hasDefaultSelectedOption) {
            select.selectedIndex = 0;
        }
    });
    const clonedSelect = clone.querySelector('select.indicator-select');
    clonedSelect.selectedIndex = 0;
    clonedSelect.setAttribute('hx-vals', JSON.stringify({row: rowIndex}));
    rows.appendChild(clone);
    htmx.process(clone);
    htmx.trigger(clonedSelect, 'change');
});
