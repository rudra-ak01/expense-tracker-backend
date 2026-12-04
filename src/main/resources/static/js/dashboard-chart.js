// Income vs Expenses line chart for the dashboard.
// Reads its data from the server-rendered table (#incomeExpenseTable),
// which doubles as the accessible table view.
(function () {
    "use strict";

    const SVG_NS = "http://www.w3.org/2000/svg";
    const container = document.getElementById("incomeExpenseChart");
    const table = document.getElementById("incomeExpenseTable");
    const tooltip = document.getElementById("chartTooltip");
    const toggle = document.getElementById("chartToggle");

    if (!container || !table) {
        return;
    }

    const currency = container.dataset.currency || "INR";

    const data = Array.from(table.querySelectorAll("tbody tr")).map(function (row) {
        return {
            month: row.dataset.month,
            income: Number(row.dataset.income) || 0,
            expense: Number(row.dataset.expense) || 0
        };
    });

    const SERIES = [
        { key: "income", name: "Income", cls: "income" },
        { key: "expense", name: "Expenses", cls: "expense" }
    ];

    // ---------- formatting ----------

    function formatter(options) {
        try {
            return new Intl.NumberFormat("en-IN", Object.assign({ style: "currency", currency: currency }, options));
        } catch (e) {
            // Unknown currency code: plain number with the code in front
            const plain = new Intl.NumberFormat("en-IN", options);
            return { format: function (v) { return currency + " " + plain.format(v); } };
        }
    }

    const fullFormat = formatter({ minimumFractionDigits: 2, maximumFractionDigits: 2 });
    const compactFormat = formatter({ notation: "compact", maximumFractionDigits: 1 });

    // ---------- helpers ----------

    // A "nice" upper bound and tick step so axis labels are round numbers.
    function niceScale(maxValue, tickCount) {
        if (maxValue <= 0) {
            return { max: 1000, step: 250 };
        }
        const rough = maxValue / tickCount;
        const magnitude = Math.pow(10, Math.floor(Math.log10(rough)));
        const residual = rough / magnitude;
        let nice;
        if (residual <= 1) nice = 1;
        else if (residual <= 2) nice = 2;
        else if (residual <= 2.5) nice = 2.5;
        else if (residual <= 5) nice = 5;
        else nice = 10;
        const step = nice * magnitude;
        return { max: Math.ceil(maxValue / step) * step, step: step };
    }

    function el(name, attrs) {
        const node = document.createElementNS(SVG_NS, name);
        Object.keys(attrs || {}).forEach(function (key) {
            node.setAttribute(key, attrs[key]);
        });
        return node;
    }

    // ---------- rendering ----------

    let activeIndex = -1;

    function render() {
        const old = container.querySelector("svg");
        if (old) {
            old.remove();
        }
        hideTooltip();
        activeIndex = -1;

        const width = container.clientWidth;
        const height = 260;
        const narrow = width < 480;
        const margin = { top: 14, right: narrow ? 14 : 78, bottom: 30, left: 64 };
        const plotW = Math.max(width - margin.left - margin.right, 50);
        const plotH = height - margin.top - margin.bottom;

        const maxValue = Math.max.apply(null, data.map(function (d) { return Math.max(d.income, d.expense); }));
        const scale = niceScale(maxValue, 4);

        // Points sit at the centre of equal-width month slots
        const step = plotW / data.length;
        const x = function (i) { return margin.left + step * (i + 0.5); };
        const y = function (v) { return margin.top + plotH - (v / scale.max) * plotH; };

        const svg = el("svg", {
            width: width,
            height: height,
            viewBox: "0 0 " + width + " " + height,
            role: "img",
            "aria-label": "Line chart of monthly income and expenses for the last " + data.length +
                " months. Use the arrow keys for each month's values, or the Show table button."
        });

        // Gridlines + y-axis labels (recessive)
        for (let v = 0; v <= scale.max + 1e-9; v += scale.step) {
            const gy = y(v);
            svg.appendChild(el("line", {
                x1: margin.left, x2: margin.left + plotW, y1: gy, y2: gy,
                class: v === 0 ? "chart-baseline" : "chart-grid"
            }));
            const label = el("text", {
                x: margin.left - 10, y: gy, class: "chart-axis-label",
                "text-anchor": "end", "dominant-baseline": "middle"
            });
            label.textContent = compactFormat.format(v);
            svg.appendChild(label);
        }

        // X-axis labels (short month names when space is tight)
        data.forEach(function (d, i) {
            const label = el("text", { x: x(i), y: height - 10, class: "chart-axis-label", "text-anchor": "middle" });
            label.textContent = step < 70 ? d.month.split(" ")[0] : d.month;
            svg.appendChild(label);
        });

        // Crosshair (hidden until hover/focus)
        const crosshair = el("line", {
            x1: 0, x2: 0, y1: margin.top, y2: margin.top + plotH,
            class: "chart-crosshair", visibility: "hidden"
        });
        svg.appendChild(crosshair);

        // Lines
        SERIES.forEach(function (s) {
            const points = data.map(function (d, i) { return x(i) + "," + y(d[s.key]); }).join(" ");
            svg.appendChild(el("polyline", { points: points, class: "chart-line line-" + s.cls }));
        });

        // Markers (2px surface ring keeps them legible where lines cross)
        const markers = {};
        SERIES.forEach(function (s) {
            markers[s.key] = data.map(function (d, i) {
                const dot = el("circle", { cx: x(i), cy: y(d[s.key]), r: 4, class: "chart-dot dot-" + s.cls });
                svg.appendChild(dot);
                return dot;
            });
        });

        // Direct labels at the line ends, unless the ends are too close to tell apart
        const last = data.length - 1;
        const endIncomeY = y(data[last].income);
        const endExpenseY = y(data[last].expense);
        if (!narrow && Math.abs(endIncomeY - endExpenseY) >= 16) {
            SERIES.forEach(function (s) {
                const label = el("text", {
                    x: x(last) + 10, y: y(data[last][s.key]),
                    class: "chart-end-label", "dominant-baseline": "middle"
                });
                label.textContent = s.name;
                svg.appendChild(label);
            });
        }

        // One hit area over the whole plot: the crosshair snaps to the nearest month
        const hit = el("rect", {
            x: margin.left, y: margin.top, width: plotW, height: plotH,
            class: "chart-hit", tabindex: "0"
        });
        svg.appendChild(hit);

        function activate(i) {
            if (i < 0 || i >= data.length) {
                return;
            }
            activeIndex = i;
            crosshair.setAttribute("x1", x(i));
            crosshair.setAttribute("x2", x(i));
            crosshair.setAttribute("visibility", "visible");
            SERIES.forEach(function (s) {
                markers[s.key].forEach(function (dot, j) {
                    dot.setAttribute("r", j === i ? 5.5 : 4);
                });
            });
            showTooltip(data[i], x(i), Math.min(y(data[i].income), y(data[i].expense)));
        }

        function deactivate() {
            activeIndex = -1;
            crosshair.setAttribute("visibility", "hidden");
            SERIES.forEach(function (s) {
                markers[s.key].forEach(function (dot) { dot.setAttribute("r", 4); });
            });
            hideTooltip();
        }

        hit.addEventListener("mousemove", function (event) {
            const box = svg.getBoundingClientRect();
            const px = event.clientX - box.left;
            const i = Math.max(0, Math.min(data.length - 1, Math.floor((px - margin.left) / step)));
            if (i !== activeIndex) {
                activate(i);
            }
        });
        hit.addEventListener("mouseleave", deactivate);
        hit.addEventListener("focus", function () { activate(data.length - 1); });
        hit.addEventListener("blur", deactivate);
        hit.addEventListener("keydown", function (event) {
            if (event.key === "ArrowLeft") {
                activate(Math.max(0, activeIndex - 1));
                event.preventDefault();
            } else if (event.key === "ArrowRight") {
                activate(Math.min(data.length - 1, activeIndex + 1));
                event.preventDefault();
            } else if (event.key === "Escape") {
                deactivate();
            }
        });

        container.appendChild(svg);

        if (maxValue <= 0) {
            const empty = el("text", {
                x: margin.left + plotW / 2, y: margin.top + plotH / 2 - 14,
                class: "chart-empty", "text-anchor": "middle"
            });
            empty.textContent = "No income or expenses in the last " + data.length + " months";
            svg.appendChild(empty);
        }
    }

    // ---------- tooltip ----------

    function showTooltip(d, x, topY) {
        const net = d.income - d.expense;
        tooltip.innerHTML =
            "<strong></strong>" +
            "<div class='tip-row'><span class='line-key key-income'></span><span>Income</span><b></b></div>" +
            "<div class='tip-row'><span class='line-key key-expense'></span><span>Expenses</span><b></b></div>" +
            "<div class='tip-row tip-net'><span></span><span>Net</span><b></b></div>";
        tooltip.querySelector("strong").textContent = d.month;
        const values = tooltip.querySelectorAll("b");
        values[0].textContent = fullFormat.format(d.income);
        values[1].textContent = fullFormat.format(d.expense);
        values[2].textContent = (net < 0 ? "−" : "+") + fullFormat.format(Math.abs(net));

        tooltip.hidden = false;
        const tipW = tooltip.offsetWidth;
        const tipH = tooltip.offsetHeight;
        // Sit beside the crosshair so the tooltip never covers the points being read
        let left = x + 14;
        if (left + tipW > container.clientWidth) {
            left = x - tipW - 14;
        }
        tooltip.style.left = Math.max(left, 0) + "px";
        tooltip.style.top = Math.max(Math.min(topY - tipH / 2, 260 - tipH), 0) + "px";
    }

    function hideTooltip() {
        if (tooltip) {
            tooltip.hidden = true;
        }
    }

    // ---------- table toggle ----------

    if (toggle) {
        toggle.addEventListener("click", function () {
            const showTable = table.hidden;
            table.hidden = !showTable;
            container.hidden = showTable;
            toggle.setAttribute("aria-pressed", String(showTable));
            toggle.textContent = showTable ? "Show chart" : "Show table";
            if (!showTable) {
                render();
            }
        });
    }

    render();

    // Redraw when the panel width changes
    if ("ResizeObserver" in window) {
        let lastWidth = container.clientWidth;
        new ResizeObserver(function () {
            if (!container.hidden && container.clientWidth !== lastWidth) {
                lastWidth = container.clientWidth;
                render();
            }
        }).observe(container);
    }
})();
