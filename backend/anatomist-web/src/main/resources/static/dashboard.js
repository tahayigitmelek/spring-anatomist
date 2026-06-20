document.addEventListener("DOMContentLoaded", () => {
    const beanTypeFilter = document.getElementById("bean-type-filter");
    const microserviceFilter = document.getElementById("microservice-filter");
    const workspaceViewSelect = document.getElementById("workspace-view-select");

    const applyFilters = () => {
        const endpointQuery = normalize(document.getElementById("endpoint-filter")?.value || "");
        const beanQuery = normalize(document.getElementById("bean-filter")?.value || "");
        const beanType = normalize(beanTypeFilter?.value || "");
        const service = normalize(microserviceFilter?.value || "");

        filterRows("[data-endpoint-row]", endpointQuery, "", service, "endpoint-empty-state");
        filterRows("[data-bean-row]", beanQuery, beanType, service, "bean-empty-state");
        filterCards("[data-service-card]", service);
        updateSummaryMetrics(service);
    };

    document.querySelectorAll(".filter-input").forEach((input) => {
        input.addEventListener("input", applyFilters);
    });

    if (beanTypeFilter) {
        beanTypeFilter.addEventListener("change", applyFilters);
    }
    if (microserviceFilter) {
        microserviceFilter.addEventListener("change", applyFilters);
    }

    applyFilters();

    const workspacePanels = document.querySelectorAll("[data-workspace-panel]");

    const showWorkspacePanel = (targetPanel) => {
        workspacePanels.forEach(panel => {
            const visible = panel.dataset.workspacePanel === targetPanel;
            panel.classList.toggle("is-active", visible);
            panel.hidden = !visible;
        });
    };

    if (workspaceViewSelect) {
        workspaceViewSelect.addEventListener("change", () => {
            showWorkspacePanel(workspaceViewSelect.value);
        });
        showWorkspacePanel(workspaceViewSelect.value || "summary");
    }
});

function filterRows(selector, query, type, service, emptyStateId) {
    const rows = Array.from(document.querySelectorAll(selector));
    if (rows.length === 0) {
        return;
    }

    let visibleCount = 0;
    rows.forEach((row) => {
        const haystack = normalize(row.dataset.search || "");
        const rowType = normalize(row.dataset.beanType || "");
        const rowService = normalize(row.dataset.service || "");
        const matchesQuery = query === "" || haystack.includes(query);
        const matchesType = type === "" || rowType === type;
        const matchesService = service === "" || rowService === service;
        const visible = matchesQuery && matchesType && matchesService;

        row.hidden = !visible;
        if (visible) {
            visibleCount += 1;
        }
    });

    const emptyState = document.getElementById(emptyStateId);
    if (emptyState) {
        emptyState.hidden = visibleCount > 0;
    }
}

function filterCards(selector, service) {
    document.querySelectorAll(selector).forEach((card) => {
        const cardService = normalize(card.dataset.service || "");
        const visible = service === "" || cardService === service;
        card.hidden = !visible;
    });
}

function updateSummaryMetrics(service) {
    const metrics = {
        "metric-beans": "beans",
        "metric-endpoints": "endpoints",
        "metric-entities": "entities",
        "metric-dtos": "dtos",
        "metric-outbound-calls": "externalCalls",
        "lane-controllers": "controllers",
        "lane-services": "services",
        "lane-repositories": "repositories",
        "lane-components": "components",
        "lane-config": "config"
    };

    const selectedCard = service === ""
        ? null
        : document.querySelector(`.microservice-card[data-service="${service}"]`);

    Object.entries(metrics).forEach(([elementId, dataKey]) => {
        const element = document.getElementById(elementId);
        if (!element) {
            return;
        }
        if (selectedCard) {
            const datasetKey = dataKeyToDatasetKey(dataKey);
            const value = selectedCard.dataset[datasetKey];
            if (value !== undefined) {
                element.textContent = value;
                return;
            }
        }
        element.textContent = element.dataset.total || element.textContent;
    });

    const combinedOpsMetric = document.getElementById("metric-combined-ops");
    if (combinedOpsMetric) {
        if (selectedCard) {
            const asyncValue = Number(selectedCard.dataset.async || "0");
            const propertyValue = Number(selectedCard.dataset.properties || "0");
            combinedOpsMetric.textContent = String(asyncValue + propertyValue);
        } else {
            const totalAsync = Number(combinedOpsMetric.dataset.totalAsync || "0");
            const totalProperties = Number(combinedOpsMetric.dataset.totalProperties || "0");
            combinedOpsMetric.textContent = String(totalAsync + totalProperties);
        }
    }
}

function dataKeyToDatasetKey(value) {
    return value.replace(/-([a-z])/g, (_, letter) => letter.toUpperCase());
}

function normalize(value) {
    return value.toLowerCase().trim();
}
