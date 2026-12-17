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

(function () {
    function populateMetricSelect(indicatorSelect, metricSelect) {
        const catalog = window.ORCHESTRATOR_METRICS || {};
        const metrics = catalog[indicatorSelect.value] || [];
        const current = metricSelect.value;
        metricSelect.innerHTML = '';
        metrics.forEach(function (key) {
            const opt = document.createElement('option');
            opt.value = key;
            opt.textContent = key;
            if (key === current) {
                opt.selected = true;
            }
            metricSelect.appendChild(opt);
        });
    }

    function renderParamInputs(indicatorSelect, container, rowIndex, side) {
        const catalog = window.ORCHESTRATOR_PARAMS || {};
        const params = catalog[indicatorSelect.value] || [];
        container.innerHTML = '';
        params.forEach(function (param) {
            const wrapper = document.createElement('div');
            wrapper.className = 'input-group input-group-sm w-auto';
            const label = document.createElement('span');
            label.className = 'input-group-text';
            label.textContent = param.paramKey;
            wrapper.appendChild(label);
            const fieldName = 'conditions[' + rowIndex + '].' + side + 'Params[' + param.paramKey + ']';
            if (Array.isArray(param.allowedValues) && param.allowedValues.length > 0) {
                const select = document.createElement('select');
                select.className = 'form-select';
                select.name = fieldName;
                param.allowedValues.forEach(function (optValue) {
                    const opt = document.createElement('option');
                    opt.value = optValue;
                    opt.textContent = optValue;
                    opt.selected = (opt.value === String(param.defaultValue ?? ''));
                    select.appendChild(opt);
                });
                wrapper.appendChild(select);
            } else {
                const input = document.createElement('input');
                input.type = 'text';
                input.className = 'form-control num-col';
                input.style.width = '80px';
                input.name = fieldName;
                input.value = param.defaultValue || '';
                input.placeholder = param.defaultValue || '';
                wrapper.appendChild(input);
            }
            container.appendChild(wrapper);
        });
    }

    function toggleRightOperand(row) {
        const typeSelect = row.querySelector('.cond-right-type');
        if (!typeSelect) {
            return;
        }
        const isIndicator = typeSelect.value === 'INDICATOR_METRIC';
        row.querySelectorAll('.cond-threshold-group').forEach(function (el) {
            el.classList.toggle('d-none', isIndicator);
        });
        row.querySelectorAll('.cond-right-indicator-group').forEach(function (el) {
            el.classList.toggle('d-none', !isIndicator);
        });
        const rightParams = row.querySelector('.cond-right-params');
        if (rightParams) {
            rightParams.classList.toggle('d-none', !isIndicator);
        }
        if (isIndicator) {
            const rightInd = row.querySelector('.cond-right-indicator');
            const rightMetric = row.querySelector('.cond-right-metric');
            const rowIndex = Number(row.dataset.row || 0);
            if (rightInd && rightMetric && rightMetric.options.length === 0) {
                populateMetricSelect(rightInd, rightMetric);
            }
            if (rightInd && rightParams && rightParams.children.length === 0) {
                renderParamInputs(rightInd, rightParams, rowIndex, 'right');
            }
        }
    }

    function initConditionRow(row) {
        const rowIndex = Number(row.dataset.row || 0);
        const leftInd = row.querySelector('.cond-left-indicator');
        const leftMetric = row.querySelector('.cond-left-metric');
        const leftParams = row.querySelector('.cond-left-params');
        const rightInd = row.querySelector('.cond-right-indicator');
        const rightMetric = row.querySelector('.cond-right-metric');
        const rightParams = row.querySelector('.cond-right-params');

        if (leftInd && leftMetric) {
            populateMetricSelect(leftInd, leftMetric);
            if (leftParams) {
                renderParamInputs(leftInd, leftParams, rowIndex, 'left');
            }
        }
        if (rightInd && rightMetric) {
            populateMetricSelect(rightInd, rightMetric);
            if (rightParams) {
                renderParamInputs(rightInd, rightParams, rowIndex, 'right');
            }
        }
        toggleRightOperand(row);
    }

    function syncBotTimeframeHint() {
        const botSelect = document.getElementById('orchestratorBot');
        if (!botSelect) {
            return;
        }
        const selectedOption = botSelect.options[botSelect.selectedIndex];
        const tfId = selectedOption?.dataset?.timeframeId;
        if (!tfId) {
            return;
        }
        const cb = document.getElementById('tf-' + tfId);
        if (cb) {
            cb.checked = true;
        }
    }

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('#newConditionRows .condition-row').forEach(initConditionRow);
        syncBotTimeframeHint();
    });

    document.addEventListener('change', function (event) {
        if (event.target.id === 'orchestratorBot') {
            syncBotTimeframeHint();
            return;
        }
        const row = event.target.closest('.condition-row');
        if (!row) {
            return;
        }
        const rowIndex = Number(row.dataset.row || 0);
        if (event.target.classList.contains('cond-left-indicator')) {
            populateMetricSelect(event.target, row.querySelector('.cond-left-metric'));
            renderParamInputs(event.target, row.querySelector('.cond-left-params'), rowIndex, 'left');
        } else if (event.target.classList.contains('cond-right-indicator')) {
            populateMetricSelect(event.target, row.querySelector('.cond-right-metric'));
            renderParamInputs(event.target, row.querySelector('.cond-right-params'), rowIndex, 'right');
        } else if (event.target.classList.contains('cond-right-type')) {
            toggleRightOperand(row);
        }
    });

    document.addEventListener('click', function (event) {
        const addBtn = event.target.closest('[data-add-condition]');
        if (addBtn) {
            const form = addBtn.closest('form');
            const container = form
                ? form.querySelector('[data-condition-rows], #newConditionRows')
                : document.getElementById('newConditionRows');
            if (!container) {
                return;
            }
            const source = container.querySelector('.condition-row');
            const rows = container.querySelectorAll('.condition-row');
            const lastRow = rows[rows.length - 1];
            const lastGroup = lastRow?.querySelector('.cond-group')?.value || '1';
            const rowIndex = rows.length;
            const clone = source.cloneNode(true);
            clone.dataset.row = String(rowIndex);
            clone.querySelectorAll('input, select').forEach(function (field) {
                if (field.name) {
                    field.name = field.name.replace(/conditions\[\d+\]/, 'conditions[' + rowIndex + ']');
                }
                if (field.classList.contains('cond-group')) {
                    field.value = lastGroup;
                    field.defaultValue = '1';
                } else if (field.tagName === 'INPUT') {
                    field.value = field.defaultValue || '';
                }
            });
            container.appendChild(clone);
            initConditionRow(clone);
            return;
        }

        const removeBtn = event.target.closest('[data-remove-condition]');
        if (removeBtn) {
            const row = removeBtn.closest('.condition-row');
            const container = row?.closest('[data-condition-rows], #newConditionRows');
            if (!container) {
                return;
            }
            const rows = container.querySelectorAll('.condition-row');
            if (rows.length <= 1) {
                return;
            }
            row.remove();
            container.querySelectorAll('.condition-row').forEach(function (remainingRow, index) {
                remainingRow.dataset.row = String(index);
                remainingRow.querySelectorAll('input, select').forEach(function (field) {
                    if (field.name) {
                        field.name = field.name.replace(/conditions\[\d+\]/, 'conditions[' + index + ']');
                    }
                });
            });
        }
    });
})();
