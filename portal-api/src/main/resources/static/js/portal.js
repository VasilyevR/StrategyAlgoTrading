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
    clone.querySelectorAll('input').forEach(function (input) {
        if (input.name.startsWith('params.')) {
            input.name = input.name.replace(/^params\.\d+\./, 'params.' + rowIndex + '.');
        } else {
            input.value = '';
        }
    });
    clone.querySelector('input[name="conditionGroup"]').value = '1';
    clone.querySelector('select.indicator-select').setAttribute('hx-vals', JSON.stringify({row: rowIndex}));
    clone.querySelector('.parameter-fields').replaceChildren();
    rows.appendChild(clone);
    htmx.process(clone);
});
