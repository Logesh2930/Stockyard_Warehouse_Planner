"use strict";

const byId = (id) => document.getElementById(id);
const formatNumber = new Intl.NumberFormat();
const number = (value) => formatNumber.format(value);
const plural = (value, unit) => `${number(value)} ${unit}${value === 1 ? "" : "s"}`;
const icon = (name) => `<svg class="icon" aria-hidden="true"><use href="#${name}"/></svg>`;
const tile = (name, color) => `<span class="tile ${color}">${icon(name)}</span>`;
const html = (value) => String(value).replace(/[&<>"']/g, (character) => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
})[character]);
const orderLabel = (id) => `PO-${String(id).padStart(3, "0")}`;
const dialog = byId("action-dialog");
const form = byId("action-form");
const toast = byId("toast");

const views = {
  overview: { label: "Overview", title: "Operations overview", kicker: "WAREHOUSE CONTROL",
    description: "Track stock levels and incoming purchase orders." },
  inventory: { label: "Inventory", title: "Inventory", kicker: "STOCK MANAGEMENT",
    description: "Search products and record stock coming in or going out." },
  orders: { label: "Purchase orders", title: "Purchase orders", kicker: "REPLENISHMENT",
    description: "Track automatic reorders and confirm incoming stock." }
};
const actions = {
  add: { endpoint: "/api/products", title: "Add product", description: "Set the opening stock and automatic reorder levels.",
    submit: "Add product", success: "Product added." },
  issue: { endpoint: "/api/stock/issue", title: "Issue stock", description: "Deduct units from a product’s on-hand stock.",
    submit: "Issue stock", success: "Stock issued." },
  receive: { endpoint: "/api/stock/receive", title: "Receive stock", description: "Record a manual receipt. Pending purchase orders stay open.",
    submit: "Receive stock", success: "Stock received." },
  "receive-order": { endpoint: "/api/orders/receive", title: "Receive purchase order",
    description: "Add the ordered units to stock and mark the order as received.",
    submit: "Confirm receipt", success: "Purchase order received." }
};
const errors = {
  "Duplicate ID": "A product with this SKU already exists.",
  "Invalid product details": "Enter a SKU and name, and set a target at least as high as the threshold.",
  "Invalid issue quantity": "Enter a positive quantity no greater than the units on hand.",
  "Invalid receipt": "The receipt must be positive and the total stock must fit within the supported limit.",
  "Already received": "This order has already been received. Reload to see its current status."
};

let state = null;
let activeView = "overview";
let activeAction = null;
let submitting = false;
let toastTimer;
let productById = new Map();

async function request(url, options) {
  const response = await fetch(url, options).catch(() => {
    throw new Error("Could not reach the warehouse server. Check that it is running and try again.");
  });
  const result = await response.json().catch(() => {
    throw new Error("The warehouse server returned an unreadable response.");
  });
  if (!response.ok) {
    const message = Object.hasOwn(errors, result.error) ? errors[result.error] : result.error;
    throw new Error(message || "The request could not be completed.");
  }
  return result;
}

function renderView() {
  const fragment = location.hash.slice(1);
  if (fragment !== "main-content") {
    activeView = Object.hasOwn(views, fragment) ? fragment : "overview";
  }
  const view = views[activeView];
  for (const [key, details] of Object.entries(views)) {
    byId(`${key}-view`).hidden = !state || view !== details;
    const link = document.querySelector(`[data-view="${key}"]`);
    if (view === details) link.setAttribute("aria-current", "page");
    else link.removeAttribute("aria-current");
  }
  document.title = `${view.label} · Stockyard`;
  byId("breadcrumb").textContent = view.label;
  byId("page-title").textContent = view.title;
  byId("page-kicker").textContent = view.kicker;
  byId("page-description").textContent = view.description;
}

function productMarkup(product, index) {
  const colors = ["blue", "green", "purple", "amber"];
  return `<div class="product">${tile("box", colors[index % colors.length])}
    <div><strong>${html(product.name)}</strong><small>${html(product.id)}</small></div></div>`;
}

function badge(label, tone) {
  return `<span class="badge ${tone}">${label}</span>`;
}

function productRow(product, index, catalogue) {
  const details = catalogue ? `<td class="number" data-label="Target">${number(product.target)}</td>` : "";
  const controls = catalogue ? `<td><div class="row-actions">
    <button class="icon-button" type="button" data-action="issue" data-product="${html(product.id)}"
      aria-label="Issue stock for ${html(product.name)}" title="Issue stock"${product.quantity === 0 ? " disabled" : ""}>${icon("issue")}</button>
    <button class="icon-button" type="button" data-action="receive" data-product="${html(product.id)}"
      aria-label="Receive stock for ${html(product.name)}" title="Receive stock">${icon("receive")}</button>
    </div></td>` : "";
  const status = product.low ? badge("Low stock", "low") : badge("In stock", "healthy");
  return `<tr><td>${productMarkup(product, index)}</td>
    <td class="number" data-label="On hand"><strong>${number(product.quantity)}</strong></td>
    <td class="number" data-label="Threshold">${number(product.threshold)}</td>
    ${details}<td>${status}</td>${controls}</tr>`;
}

function renderInventory() {
  if (!state) return;
  const search = byId("search").value.trim().toLowerCase();
  const filter = byId("stock-filter").value;
  const products = state.products.filter((product) => {
    const matchesText = product.name.toLowerCase().includes(search) || product.id.toLowerCase().includes(search);
    return matchesText && (filter === "all" || product.low === (filter === "low"));
  });
  byId("inventory-rows").innerHTML = products.map((product, index) => productRow(product, index, true)).join("");
  byId("inventory-summary").textContent = `${plural(products.length, "product")} shown · ${number(state.products.length)} total`;
  const empty = byId("inventory-empty");
  empty.hidden = products.length !== 0;
  empty.textContent = state.products.length ? "No products match your search and filters." : "Add a product to start tracking stock.";
}

function renderOrders() {
  if (!state) return;
  const filter = byId("order-filter").value;
  const orders = state.orders.filter((order) => filter === "all" || order.received === (filter === "received"));
  byId("order-rows").innerHTML = orders.map((order, index) => {
    const label = orderLabel(order.id);
    const status = order.received ? badge("Received", "healthy") : badge("Pending", "pending");
    const action = order.received ? `<span class="completed">Complete</span>` :
      `<button class="button secondary" type="button" data-action="receive-order" data-order="${order.id}"
        aria-label="Receive order ${label}">${icon("receive")} Receive order</button>`;
    return `<tr><td class="order-id">${label}</td><td class="product-cell">${productMarkup(productById.get(order.productId), index)}</td>
      <td class="number" data-label="Units"><strong>${number(order.quantity)}</strong></td><td>${status}</td><td>${action}</td></tr>`;
  }).join("");
  byId("orders-summary").textContent = `${plural(orders.length, "order")} shown · ${number(state.orders.length)} total`;
  const empty = byId("orders-empty");
  empty.hidden = orders.length !== 0;
  empty.textContent = state.orders.length ? "No orders match this status." :
    "No purchase orders yet. Orders appear here when stock drops below its threshold.";
}

function renderSnapshot(pending) {
  byId("product-count").textContent = number(state.products.length);
  byId("units-count").textContent = number(state.products.reduce((total, product) => total + product.quantity, 0));
  byId("low-count").textContent = number(state.products.filter((product) => product.low).length);
  byId("pending-count").textContent = number(pending.length);
  byId("snapshot-rows").innerHTML = state.products.slice(0, 6).map((product, index) => productRow(product, index, false)).join("");
  byId("snapshot-empty").hidden = state.products.length !== 0;
  byId("queue").innerHTML = pending.slice(0, 4).map((order) => `<li>${tile("order-icon", "purple")}
    <div class="queue-product"><strong>${html(productById.get(order.productId).name)}</strong>
    <small>${orderLabel(order.id)} · Pending</small></div>
    <span class="queue-units">+${plural(order.quantity, "unit")}</span></li>`).join("");
  byId("queue-empty").hidden = pending.length !== 0;
}

function updateState(result) {
  state = result;
  productById = new Map(state.products.map((product) => [product.id, product]));
  const pending = state.orders.filter((order) => !order.received);
  byId("nav-orders").textContent = number(pending.length);
  byId("nav-orders").hidden = pending.length === 0;
  setSession(state.demo ? "Demo session" : "Local session", "ready");
  document.querySelector('[data-action="add"]').disabled = false;
  const canIssue = state.products.some((product) => product.quantity > 0);
  for (const button of document.querySelectorAll('[data-action="issue"]:not([data-product])')) {
    button.disabled = !canIssue;
  }
  for (const button of document.querySelectorAll('[data-action="receive"]:not([data-product])')) {
    button.disabled = !state.products.length;
  }
  renderSnapshot(pending);
  renderInventory();
  renderOrders();
  renderView();
}

function setSession(label, mode) {
  const session = byId("session");
  session.className = `session ${mode}`;
  session.replaceChildren(document.createElement("span"), label);
}

async function load() {
  const status = byId("load-status");
  status.hidden = false;
  status.textContent = "Loading warehouse data…";
  setSession("Connecting", "");
  try {
    updateState(await request("/api/state"));
    status.hidden = true;
  } catch (error) {
    setSession("Disconnected", "offline");
    const retry = document.createElement("button");
    retry.type = "button";
    retry.className = "button secondary";
    retry.textContent = "Retry";
    retry.addEventListener("click", load);
    status.replaceChildren(error.message, retry);
  }
}

function field(label, input, help = "") {
  return `<label class="field">${label}${input}${help ? `<small>${help}</small>` : ""}</label>`;
}

function quantityInput(name, minimum, value = "", autofocus = false) {
  return `<input name="${name}" type="number" min="${minimum}" max="2147483647" step="1" value="${value}" required${autofocus ? " autofocus" : ""}>`;
}

function addFields() {
  return `<div class="fields">
    ${field("Product name", '<input name="name" type="text" maxlength="100" required autofocus>')}
    ${field("SKU", '<input name="id" type="text" maxlength="32" required>', "Use a unique product identifier, such as WH-1010.")}
    <div class="numbers">
      ${field("Opening stock", quantityInput("quantity", 0, 0))}
      ${field("Threshold", quantityInput("threshold", 1), "Order below this.")}
      ${field("Target stock", quantityInput("target", 1), "Stock to aim for.")}
    </div>
  </div>`;
}

function stockFields(productId, issuing) {
  const products = issuing ? state.products.filter((product) => product.quantity > 0) : state.products;
  const options = products.map((product) => `<option value="${html(product.id)}"${product.id === productId ? " selected" : ""}>
    ${html(product.name)} · ${html(product.id)}</option>`).join("");
  return `<div class="fields">
    ${field("Product", `<select name="id" required${productId ? "" : " autofocus"}>${options}</select>`)}
    <label class="field">Units${quantityInput("quantity", 1, "", Boolean(productId))}<small id="stock-hint"></small></label>
  </div>`;
}

function updateStockHint() {
  const id = form.elements.namedItem("id").value;
  const product = productById.get(id);
  byId("stock-hint").textContent = `${plural(product.quantity, "unit")} on hand.`;
  if (activeAction === "issue") form.elements.namedItem("quantity").max = product.quantity;
}

function receiptFields(orderId) {
  const order = state.orders.find((item) => item.id === orderId && !item.received);
  if (!order) return "";
  const product = productById.get(order.productId);
  return `<input name="orderId" type="hidden" value="${order.id}">
    <p class="receipt-summary"><strong>${orderLabel(order.id)}</strong> · ${html(product.name)}<br>
    ${plural(order.quantity, "unit")} will be added to the current ${number(product.quantity)}.</p>`;
}

function openAction(button) {
  if (!state || dialog.open) return;
  const key = button.dataset.action;
  const action = actions[key];
  let fields;
  if (key === "add") fields = addFields();
  else if (key === "receive-order") fields = receiptFields(Number(button.dataset.order));
  else fields = stockFields(button.dataset.product, key === "issue");
  if (!fields) return;

  activeAction = key;
  byId("dialog-title").textContent = action.title;
  byId("dialog-description").textContent = action.description;
  byId("dialog-fields").innerHTML = fields;
  byId("submit-action").textContent = action.submit;
  byId("form-error").hidden = true;
  if (key === "add") {
    const threshold = form.elements.namedItem("threshold");
    const target = form.elements.namedItem("target");
    threshold.addEventListener("input", () => { target.min = threshold.value || 1; });
  }
  if (key === "issue" || key === "receive") {
    form.elements.namedItem("id").addEventListener("change", updateStockHint);
    updateStockHint();
  }
  dialog.showModal();
}

function setSubmitting(busy, action) {
  submitting = busy;
  for (const id of ["submit-action", "cancel-dialog", "close-dialog"]) byId(id).disabled = busy;
  byId("submit-action").textContent = busy ? "Saving…" : action.submit;
  byId("dialog-fields").inert = busy;
}

form.addEventListener("submit", async (event) => {
  event.preventDefault();
  if (submitting) return;
  const action = actions[activeAction];
  const body = new URLSearchParams(new FormData(form));
  byId("form-error").hidden = true;
  setSubmitting(true, action);
  try {
    const result = await request(action.endpoint, { method: "POST", headers: { "X-Stockyard-Request": "1" }, body });
    dialog.close();
    updateState(result);
    if (document.activeElement === document.body) byId("main-content").focus({ preventScroll: true });
    const extra = result.createdOrder ? ` ${orderLabel(result.createdOrder)} was created automatically.` : "";
    toast.textContent = action.success + extra;
    clearTimeout(toastTimer);
    toastTimer = setTimeout(() => { toast.textContent = ""; }, 5000);
  } catch (error) {
    const status = byId("form-error");
    status.hidden = false;
    status.textContent = error.message;
  } finally {
    setSubmitting(false, action);
  }
});

document.addEventListener("click", (event) => {
  const button = event.target.closest("button[data-action]");
  if (button) openAction(button);
});
byId("close-dialog").addEventListener("click", () => dialog.close());
byId("cancel-dialog").addEventListener("click", () => dialog.close());
dialog.addEventListener("cancel", (event) => { if (submitting) event.preventDefault(); });
byId("search").addEventListener("input", renderInventory);
byId("stock-filter").addEventListener("change", renderInventory);
byId("order-filter").addEventListener("change", renderOrders);
window.addEventListener("hashchange", () => {
  const previous = activeView;
  renderView();
  if (activeView !== previous) {
    window.scrollTo(0, 0);
    byId("main-content").focus({ preventScroll: true });
  }
});

renderView();
load();
