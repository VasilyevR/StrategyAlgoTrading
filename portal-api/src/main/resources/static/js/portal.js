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

    document.body.addEventListener('htmx:afterSwap', function (event) {
        const target = event.detail?.target;
        if (target && target.id === 'orchestratorTemplates') {
            target.querySelectorAll('#newConditionRows .condition-row').forEach(initConditionRow);
        }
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

(function () {
    function syncOrderVolumeDefaults(select) {
        const form = select.closest('form');
        const input = form?.querySelector('[data-order-volume-input]');
        const label = form?.querySelector('[data-order-volume-label]');
        const kellyContainer = form?.querySelector('[data-kelly-container]');
        const defaultHint = form?.querySelector('[data-default-params-hint]');
        const isRisk = select.value === 'RISK_PERCENT';

        if (label) {
            label.textContent = isRisk ? 'Risk %' : 'Order volume';
        }
        if (kellyContainer) {
            kellyContainer.classList.toggle('d-none', !isRisk);
        }
        if (defaultHint) {
            defaultHint.classList.toggle('d-none', isRisk && Boolean(kellyContainer));
        }
        if (!input) {
            return;
        }
        if (isRisk) {
            input.placeholder = '1.0';
            if (!input.value.trim()) {
                input.value = '1.0';
                input.dataset.autoDefault = 'true';
            }
        } else {
            input.placeholder = '0.01';
            if (input.dataset.autoDefault === 'true') {
                input.value = '';
                delete input.dataset.autoDefault;
            }
        }
    }

    document.addEventListener('change', function (event) {
        if (event.target.matches('[data-sizing-mode-select]')) {
            syncOrderVolumeDefaults(event.target);
        }
    });

    document.addEventListener('input', function (event) {
        if (event.target.matches('[data-order-volume-input]')) {
            delete event.target.dataset.autoDefault;
        }
    });

    document.addEventListener('DOMContentLoaded', function () {
        document.querySelectorAll('[data-sizing-mode-select]').forEach(syncOrderVolumeDefaults);
    });

    document.addEventListener('click', function (event) {
        const btn = event.target.closest('[data-kelly-risk]');
        if (!btn) {
            return;
        }
        const targetInput = document.getElementById(btn.dataset.targetInput);
        const statusTarget = document.getElementById(btn.dataset.statusTarget);
        btn.disabled = true;
        if (statusTarget) {
            statusTarget.textContent = 'Calculating...';
        }
        fetch(btn.dataset.url, {
            headers: {'Accept': 'application/json'}
        })
            .then(function (response) {
                if (!response.ok) {
                    throw new Error('Request failed');
                }
                return response.json();
            })
            .then(function (data) {
                const recommended = Number(data.recommendedRiskPercent).toFixed(1);
                if (targetInput) {
                    targetInput.value = recommended;
                }
                if (statusTarget) {
                    const trades = data.closedTrades ?? 0;
                    const winRate = Number(data.winRatePercent ?? 0).toFixed(1);
                    if (!data.positiveExpectancy) {
                        statusTarget.textContent = 'Kelly: ' + recommended + '% default (negative expectancy; ' + trades + ' trades, WR ' + winRate + '%)';
                    } else if (data.payoffRatio == null) {
                        statusTarget.textContent = 'Kelly: ' + recommended + '% default (no losses yet; ' + trades + ' trades, WR ' + winRate + '%)';
                    } else {
                        const ratio = Number(data.payoffRatio).toFixed(2);
                        statusTarget.textContent = 'Kelly: ' + recommended + '% (' + trades + ' trades, WR ' + winRate + '%, R=' + ratio + ')';
                    }
                }
            })
            .catch(function () {
                if (statusTarget) {
                    statusTarget.textContent = 'Kelly calculation unavailable.';
                }
            })
            .finally(function () {
                btn.disabled = false;
            });
    });
})();

(function () {
    function initBacktestDatePicker(root) {
        if (typeof flatpickr !== 'function') {
            return;
        }
        const scope = root && typeof root.querySelector === 'function' ? root : document;
        const dateInput = scope.querySelector('#backtestDateRange');
        if (!dateInput || dateInput._flatpickr) {
            return;
        }
        const fromInput = scope.querySelector('#backtestFromDate') || document.getElementById('backtestFromDate');
        const toInput = scope.querySelector('#backtestToDate') || document.getElementById('backtestToDate');
        if (!fromInput || !toInput) {
            return;
        }
        const defaultDates = [];
        if (fromInput.value && toInput.value) {
            defaultDates.push(fromInput.value, toInput.value);
        }

        function syncHiddenInputs(selectedDates, _dateStr, instance) {
            if (selectedDates.length === 2) {
                fromInput.value = instance.formatDate(selectedDates[0], 'Y-m-d');
                toInput.value = instance.formatDate(selectedDates[1], 'Y-m-d');
                dateInput.classList.remove('is-invalid');
            } else {
                toInput.value = '';
            }
        }

        flatpickr(dateInput, {
            mode: 'range',
            allowInput: false,
            dateFormat: 'Y-m-d',
            maxDate: dateInput.dataset.maxDate || 'today',
            defaultDate: defaultDates,
            onChange: syncHiddenInputs,
            onClose: syncHiddenInputs
        });

        const form = dateInput.closest('form');
        if (form) {
            const validateRangeSelection = function (event) {
                const picker = dateInput._flatpickr;
                const hasTwoDates = picker && picker.selectedDates.length === 2;
                if (!hasTwoDates || !fromInput.value || !toInput.value) {
                    event.preventDefault();
                    dateInput.classList.add('is-invalid');
                    if (picker) {
                        picker.open();
                    }
                }
            };
            form.addEventListener('submit', validateRangeSelection);
            form.addEventListener('htmx:beforeRequest', validateRangeSelection);
        }
    }

    document.addEventListener('DOMContentLoaded', function () {
        initBacktestDatePicker(document);
    });

    document.body.addEventListener('htmx:afterSwap', function (event) {
        initBacktestDatePicker(event.detail?.target || document);
    });
})();
