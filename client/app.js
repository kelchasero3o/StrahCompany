(() => {
  "use strict";

  const app = document.getElementById("app");
  const toast = document.getElementById("toast");
  const state = { user: null, view: "dashboard", busy: false };
  const roles = { ceo: "CEO", admin: "Администратор", manager: "Менеджер", client: "Клиент" };
  const views = {
    dashboard: "Обзор", objects: "Мои объекты", catalog: "Каталог страховок",
    applications: "Заявки на полис", policies: "Полисы", claims: "Страховые случаи",
    clients: "Клиенты", users: "Пользователи", approvals: "Заявки на роли",
    audit: "Журнал событий", account: "Профиль"
  };
  const applicationStatuses = {
    new: "Новая", in_progress: "В работе", under_review: "На проверке",
    approved: "Одобрена", rejected: "Отклонена"
  };
  const claimStatuses = { new: "Новая", in_progress: "В работе", closed: "Закрыта" };
  const policyStatuses = { active: "Действует", upcoming: "Ожидает начала", expired: "Истёк" };
  const detailLabels = {
    make: "Марка", model: "Модель", registrationNumber: "Госномер", vin: "VIN",
    year: "Год выпуска", enginePower: "Мощность, л.с.", value: "Оценочная стоимость",
    address: "Адрес", area: "Площадь, м²", insuredValue: "Страховая сумма",
    insuredName: "Застрахованное лицо", birthDate: "Дата рождения",
    destination: "Направление", durationDays: "Дней", petType: "Вид животного",
    breed: "Порода", age: "Возраст", description: "Описание"
  };
  const auditNames = {
    registered: "Регистрация", login_succeeded: "Вход", login_failed: "Неудачный вход",
    logout: "Выход", profile_updated: "Изменение профиля", password_changed: "Смена пароля",
    role_requested: "Запрос роли", role_request_approved: "Роль одобрена",
    role_request_rejected: "Роль отклонена", insurance_object_created: "Добавлен объект",
    insurance_object_updated: "Изменён объект", insurance_object_deleted: "Удалён объект",
    insurance_product_created: "Добавлен страховой продукт",
    insurance_product_updated: "Изменён страховой продукт",
    policy_application_submitted: "Подана заявка на полис",
    policy_application_status_changed: "Изменён статус заявки",
    policy_renewal_requested: "Создана заявка на продление",
    insurance_claim_submitted: "Подана заявка на выплату",
    insurance_claim_status_changed: "Изменён статус страхового случая",
    user_created: "Создан пользователь", user_blocked: "Пользователь заблокирован",
    user_unblocked: "Пользователь разблокирован", user_role_changed: "Изменена роль",
    password_reset: "Сброшен пароль", demo_client_registered: "Демо-регистрация",
    demo_application_reviewed: "Демо-проверка заявки", demo_policy_issued: "Демо-выдача полиса",
    demo_catalog_updated: "Демо-каталог", demo_claim_submitted: "Демо-заявка на выплату",
    demo_claim_closed: "Демо-закрытие страхового случая"
  };

  function escapeHtml(value) {
    return String(value ?? "").replace(/[&<>"']/g, char => ({
      "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
    })[char]);
  }

  function money(value) {
    return new Intl.NumberFormat("ru-RU", {
      style: "currency", currency: "RUB", maximumFractionDigits: 2
    }).format(Number(value || 0));
  }

  function date(value) {
    if (!value) return "—";
    const parsed = new Date(`${String(value).slice(0, 10)}T00:00:00`);
    return Number.isNaN(parsed.valueOf()) ? escapeHtml(value)
      : new Intl.DateTimeFormat("ru-RU", { dateStyle: "medium" }).format(parsed);
  }

  function dateTime(value) {
    if (!value) return "—";
    const parsed = new Date(value);
    return Number.isNaN(parsed.valueOf()) ? escapeHtml(value)
      : new Intl.DateTimeFormat("ru-RU", { dateStyle: "medium", timeStyle: "short" }).format(parsed);
  }

  function csrfToken() {
    const token = document.cookie.split("; ").find(item => item.startsWith("CSRF-TOKEN="));
    return token ? decodeURIComponent(token.slice("CSRF-TOKEN=".length)) : "";
  }

  async function api(path, options = {}) {
    const method = (options.method || "GET").toUpperCase();
    const headers = new Headers(options.headers || {});
    const request = { ...options, method, headers, credentials: "same-origin", cache: "no-store" };
    if (options.body !== undefined) {
      headers.set("Content-Type", "application/json");
      request.body = JSON.stringify(options.body);
    }
    if (!["GET", "HEAD", "OPTIONS"].includes(method)) {
      const csrf = csrfToken();
      if (csrf) headers.set("X-CSRF-Token", csrf);
    }
    const response = await fetch(`/api${path}`, request);
    const text = await response.text();
    let data = {};
    if (text) {
      try { data = JSON.parse(text); }
      catch { data = { error: "Сервер вернул некорректный ответ" }; }
    }
    if (!response.ok) {
      const error = new Error(data.error || `Ошибка ${response.status}`);
      error.status = response.status;
      throw error;
    }
    return data;
  }

  function notify(message, error = false) {
    toast.textContent = message;
    toast.classList.toggle("error", error);
    toast.classList.add("visible");
    clearTimeout(notify.timer);
    notify.timer = setTimeout(() => toast.classList.remove("visible"), 4200);
  }

  function passwordField(id, name, label, autocomplete, minLength = 1) {
    return `<div class="field"><label for="${escapeHtml(id)}">${escapeHtml(label)}</label>
      <div class="password-control">
        <input id="${escapeHtml(id)}" name="${escapeHtml(name)}" type="password"
          autocomplete="${escapeHtml(autocomplete)}" required minlength="${minLength}" maxlength="128">
        <button class="button button-secondary button-small password-toggle" type="button"
          data-action="toggle-password" data-target="${escapeHtml(id)}"
          aria-label="Показать пароль" aria-pressed="false">Показать</button>
      </div></div>`;
  }

  function brand() {
    return `<div class="brand"><span class="brand-mark" aria-hidden="true">С</span>
      <div>Страховая компания<small>Обработка заявок и управление полисами</small></div></div>`;
  }

  function showLogin(message = "", mode = "login") {
    state.user = null;
    const registering = mode === "register";
    app.innerHTML = `<main class="login-wrap"><section class="login-card">
      ${brand()}
      <h1>${registering ? "Регистрация" : "Войти в систему"}</h1>
      <p>${registering ? "Создайте аккаунт клиента или отправьте запрос на роль" : "Личный кабинет страховой компании"}</p>
      ${message ? `<div class="notice">${escapeHtml(message)}</div>` : ""}
      ${registering ? `<form data-form="register" class="grid">
        <div class="field"><label for="register-full-name">ФИО</label>
          <input id="register-full-name" name="fullName" autocomplete="name" required maxlength="160"></div>
        <div class="field"><label for="register-name">Логин</label>
          <input id="register-name" name="username" autocomplete="username" required minlength="3"
            maxlength="80" pattern="[A-Za-z0-9._-]+"></div>
        <div class="field"><label for="register-role">Роль</label><select id="register-role" name="requestedRole">
          <option value="client">Клиент — доступ сразу</option>
          <option value="manager">Менеджер — после одобрения CEO</option>
          <option value="admin">Администратор — после одобрения CEO</option>
        </select><span class="field-help">До решения CEO аккаунт действует с правами клиента.</span></div>
        ${passwordField("register-password", "password", "Пароль (12–128 символов)", "new-password", 12)}
        ${passwordField("register-confirm-password", "confirmPassword", "Повторите пароль", "new-password", 12)}
        <div class="form-error" id="login-error"></div>
        <button class="button button-primary" type="submit">Зарегистрироваться</button>
      </form>` : `<form data-form="login" class="grid">
        <div class="field"><label for="login-name">Логин</label>
          <input id="login-name" name="username" autocomplete="username" required maxlength="80"></div>
        ${passwordField("login-password", "password", "Пароль", "current-password")}
        <div class="form-error" id="login-error"></div>
        <button class="button button-primary" type="submit">Войти</button>
      </form>`}
      <button class="link-button" type="button" data-action="${registering ? "show-login" : "show-register"}">
        ${registering ? "Уже есть аккаунт? Войти" : "Создать аккаунт"}
      </button>
      ${registering ? "" : '<p class="small muted login-note">Сессия сохраняется в этом браузере.</p>'}
    </section></main>`;
  }

  function navItems() {
    if (state.user.role === "client") {
      return ["dashboard", "objects", "catalog", "applications", "policies", "claims", "account"];
    }
    const manager = ["dashboard", "applications", "policies", "claims", "clients", "account"];
    if (state.user.role === "manager") return manager;
    const admin = ["dashboard", "applications", "policies", "claims", "clients", "catalog", "users", "audit", "account"];
    if (state.user.role === "admin") return admin;
    return [...admin, "approvals"];
  }

  function shell() {
    if (!state.user) return;
    if (state.user.mustChangePassword && state.view !== "account") state.view = "account";
    const links = navItems().map(view => `<button class="nav-button ${state.view === view ? "active" : ""}"
      type="button" data-view="${view}">${escapeHtml(views[view])}</button>`).join("");
    app.innerHTML = `<header class="app-header">
      ${brand()}
      <div class="header-right">
        <div class="user-chip"><strong>${escapeHtml(state.user.fullName)}</strong>
          <span>${escapeHtml(roles[state.user.role] || state.user.role)}</span></div>
        <button class="button button-secondary button-small" type="button" data-action="logout">Выйти</button>
      </div>
    </header><main class="layout">
      <nav class="nav-bar" aria-label="Основная навигация">${links}</nav>
      <section id="page-content"><div class="loading-screen compact-loading"><p>Загружаем данные…</p></div></section>
    </main>`;
    renderView();
  }

  function heading(title, description = "", actions = "") {
    return `<div class="page-heading"><div><h1>${escapeHtml(title)}</h1>
      ${description ? `<p>${escapeHtml(description)}</p>` : ""}</div>
      ${actions ? `<div class="heading-actions">${actions}</div>` : ""}</div>`;
  }

  function statCard(label, value, hint = "") {
    return `<article class="stat-card"><span class="stat-label">${escapeHtml(label)}</span>
      <strong class="stat-value">${escapeHtml(value)}</strong><span class="stat-hint">${escapeHtml(hint)}</span></article>`;
  }

  function emptyState(title, message) {
    return `<div class="empty-state"><strong>${escapeHtml(title)}</strong>${escapeHtml(message)}</div>`;
  }

  function statusBadge(status, names = {}) {
    return `<span class="status status-${escapeHtml(status)}">${escapeHtml(names[status] || status)}</span>`;
  }

  async function renderView() {
    const target = document.getElementById("page-content");
    if (!target || !state.user) return;
    target.innerHTML = '<div class="loading-screen compact-loading"><p>Загружаем данные…</p></div>';
    try {
      const pages = {
        dashboard: dashboardPage, objects: objectsPage, catalog: catalogPage,
        applications: applicationsPage, policies: policiesPage, claims: claimsPage,
        clients: clientsPage, users: usersPage, approvals: approvalsPage,
        audit: auditPage, account: accountPage
      };
      target.innerHTML = await (pages[state.view] || accountPage)();
    } catch (error) {
      if (error.status === 401) {
        showLogin("Сессия завершена. Войдите снова.");
        return;
      }
      target.innerHTML = `<div class="panel"><h2>Не удалось загрузить данные</h2>
        <p class="muted">${escapeHtml(error.message)}</p>
        <button class="button button-secondary" type="button" data-action="refresh">Повторить</button></div>`;
    }
  }

  async function dashboardPage() {
    const stats = await api("/stats");
    const client = state.user.role === "client";
    const roleNotice = client && state.user.roleRequestStatus === "pending"
      ? `<div class="notice">Запрос роли «${escapeHtml(roles[state.user.requestedRole] || state.user.requestedRole)}»
          ожидает решения CEO. Пока доступны права клиента.</div>` : "";
    const rows = (stats.recentApplications || []).map(item => `<tr>
      <td><span class="primary-cell">Заявка #${escapeHtml(item.id)}</span>
        <span class="secondary-cell">${escapeHtml(item.clientName || "")}</span></td>
      <td>${escapeHtml(item.productName)}</td><td>${escapeHtml(item.objectTitle)}</td>
      <td>${money(item.estimatedPrice)}</td><td>${statusBadge(item.status, applicationStatuses)}</td></tr>`).join("");
    return `${heading("Обзор", `Здравствуйте, ${state.user.fullName}. Сводка по страхованию.`)}
      ${roleNotice}
      <div class="grid stats-grid">
        ${statCard(client ? "Мои полисы" : "Полисов в системе", stats.policyCount, "Всего выдано")}
        ${statCard("Действующие полисы", stats.activePolicies, "На текущую дату")}
        ${statCard(client ? "Мои заявки" : "Заявки на рассмотрении", stats.pendingApplications, "Открытые этапы")}
        ${statCard(client ? "Стоимость полисов" : "Сумма премий", money(stats.totalPremium), "Итог по выданным полисам")}
      </div>
      <div class="grid two-column">
        <section class="panel"><h2>${client ? "Последние мои заявки" : "Последние заявки клиентов"}</h2>
          ${rows ? `<div class="table-wrap"><table><thead><tr><th>Заявка</th><th>Продукт</th>
            <th>Объект</th><th>Расчёт</th><th>Статус</th></tr></thead><tbody>${rows}</tbody></table></div>`
            : emptyState("Заявок пока нет", "Новые заявки появятся в этом разделе.")}</section>
        <section class="panel"><h2>Быстрые действия</h2>
          <p class="muted small">${client ? "Добавьте объект, выберите продукт и отправьте заявку." : "Работайте с заявками и страховыми случаями."}</p>
          <div class="grid">
            ${client ? '<button class="button button-primary" data-view="applications">Оформить полис</button><button class="button button-secondary" data-view="objects">Мои объекты</button>'
              : '<button class="button button-primary" data-view="applications">Открыть заявки</button><button class="button button-secondary" data-view="claims">Страховые случаи</button>'}
          </div>
        </section>
      </div>`;
  }

  function objectTypeOptions(types, selected = "") {
    return types.map(type => `<option value="${escapeHtml(type.code)}" ${type.code === selected ? "selected" : ""}>
      ${escapeHtml(type.name)}</option>`).join("");
  }

  function field(name, label, value = "", type = "text", required = false, hint = "") {
    const attributes = type === "number" ? 'step="any"' : "";
    const maxLength = type === "password" ? 128 : type === "text" ? 300 : 40;
    return `<div class="field"><label>${escapeHtml(label)}
      <input name="${escapeHtml(name)}" type="${type}" value="${escapeHtml(value)}"
        ${attributes} ${required ? "required" : ""} maxlength="${maxLength}"></label>
      ${hint ? `<span class="field-help">${escapeHtml(hint)}</span>` : ""}</div>`;
  }

  function detailsFields(typeCode, details = {}) {
    const d = details || {};
    if (typeCode === "vehicle") {
      return `<div class="form-grid">
        ${field("detail.make", "Марка", d.make || "", "text", true)}
        ${field("detail.model", "Модель", d.model || "", "text", true)}
        ${field("detail.registrationNumber", "Государственный номер", d.registrationNumber || "", "text", true)}
        ${field("detail.vin", "VIN (17 символов)", d.vin || "", "text", true)}
        ${field("detail.year", "Год выпуска", d.year || "", "number")}
        ${field("detail.enginePower", "Мощность двигателя, л.с.", d.enginePower || "", "number")}
        ${field("detail.value", "Оценочная стоимость, ₽", d.value || "", "number")}
      </div>`;
    }
    if (typeCode === "real_estate") {
      return `<div class="form-grid">
        ${field("detail.address", "Адрес", d.address || "", "text")}
        ${field("detail.area", "Площадь, м²", d.area || "", "number", true)}
        ${field("detail.value", "Стоимость, ₽", d.value || "", "number", true)}
        ${field("detail.insuredValue", "Страховая сумма, ₽", d.insuredValue || "", "number")}
      </div>`;
    }
    if (["life", "health"].includes(typeCode)) {
      return `<div class="form-grid">
        ${field("detail.insuredName", "ФИО застрахованного", d.insuredName || "", "text", true)}
        ${field("detail.birthDate", "Дата рождения", d.birthDate || "", "date")}
        ${field("detail.insuredValue", "Страховая сумма, ₽", d.insuredValue || "", "number")}
      </div>`;
    }
    if (typeCode === "travel") {
      return `<div class="form-grid">
        ${field("detail.destination", "Страна / направление", d.destination || "", "text", true)}
        ${field("detail.durationDays", "Продолжительность, дней", d.durationDays || "", "number", true)}
        ${field("detail.insuredValue", "Страховая сумма, ₽", d.insuredValue || "", "number")}
      </div>`;
    }
    if (typeCode === "pet") {
      return `<div class="form-grid">
        ${field("detail.petType", "Вид животного", d.petType || "", "text", true)}
        ${field("detail.breed", "Порода", d.breed || "", "text")}
        ${field("detail.age", "Возраст, лет", d.age || "", "number")}
        ${field("detail.value", "Оценочная стоимость, ₽", d.value || "", "number")}
      </div>`;
    }
    return `<div class="form-grid">
      ${field("detail.address", "Адрес / место", d.address || "", "text")}
      ${field("detail.description", "Описание объекта", d.description || "", "text", true)}
      ${field("detail.value", "Стоимость, ₽", d.value || "", "number")}
      ${field("detail.area", "Площадь, м²", d.area || "", "number")}
      ${field("detail.durationDays", "Срок, дней", d.durationDays || "", "number")}
      ${field("detail.enginePower", "Мощность, л.с.", d.enginePower || "", "number")}
      ${field("detail.insuredValue", "Страховая сумма, ₽", d.insuredValue || "", "number")}
    </div>`;
  }

  function objectSummary(details) {
    return Object.entries(details || {}).map(([key, value]) =>
      `<span>${escapeHtml(detailLabels[key] || key)}: ${escapeHtml(value)}</span>`).join(" · ");
  }

  async function objectsPage() {
    const [objects, types] = await Promise.all([api("/objects"), api("/object-types")]);
    const typeOptions = objectTypeOptions(types);
    const rows = objects.map(object => `<tr>
      <td><span class="primary-cell">${escapeHtml(object.title)}</span>
        <span class="secondary-cell">${escapeHtml(objectTypeName(types, object.objectTypeCode))}</span></td>
      <td class="object-details">${objectSummary(object.details)}</td>
      <td><details class="details-row"><summary>Изменить</summary>
        <form data-form="object-edit" data-id="${escapeHtml(object.id)}" class="form-panel client-edit">
          <div class="field"><label>Название</label><input name="title" required maxlength="160" value="${escapeHtml(object.title)}"></div>
          <div class="field"><label>Тип объекта</label><select name="objectTypeCode" data-object-type-selector
            data-target="object-fields-edit-${escapeHtml(object.id)}">${objectTypeOptions(types, object.objectTypeCode)}</select></div>
          <div id="object-fields-edit-${escapeHtml(object.id)}">${detailsFields(object.objectTypeCode, object.details)}</div>
          <button class="button button-primary button-small" type="submit">Сохранить</button>
          <button class="button button-danger button-small" type="button" data-action="delete-object"
            data-id="${escapeHtml(object.id)}">Удалить</button>
        </form></details></td></tr>`).join("");
    return `${heading("Мои объекты страхования", "Добавляйте автомобиль, недвижимость, жизнь и другие объекты.")}
      <details class="accordion" open><summary>＋ Добавить объект</summary><div class="accordion-content">
        <form data-form="object-create" class="form-grid">
          <div class="field"><label>Название объекта</label><input name="title" required maxlength="160"
            placeholder="Например, Toyota Camry"></div>
          <div class="field"><label>Тип объекта</label><select name="objectTypeCode" data-object-type-selector
            data-target="object-fields-create">${typeOptions}</select></div>
          <div class="span-2" id="object-fields-create">${detailsFields(types[0]?.code || "other")}</div>
          <div class="form-actions span-2"><button class="button button-primary" type="submit">Добавить объект</button></div>
        </form></div></details>
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr><th>Объект</th>
        <th>Характеристики</th><th>Действия</th></tr></thead><tbody>${rows}</tbody></table>`
        : emptyState("Объектов пока нет", "Добавьте объект, чтобы оформить полис.")}</div></section>`;
  }

  function objectTypeName(types, code) {
    return types.find(type => type.code === code)?.name || code;
  }

  function pricingLabel(product) {
    if (product.pricingMode === "fixed") return `Фиксированная цена: ${money(product.basePrice)}`;
    const bases = { object_value: "стоимости объекта", area: "площади", insured_value: "страховой суммы",
      days: "количества дней", engine_power: "мощности двигателя" };
    const rate = Number(product.rate || 0).toLocaleString("ru-RU", { maximumFractionDigits: 8 });
    return `Расчётная: ${money(product.basePrice)} + ${rate} × ${bases[product.pricingBasis] || product.pricingBasis}`;
  }

  function productFields(types, product = {}) {
    const mode = product.pricingMode || "fixed";
    return `<div class="form-grid">
      ${field("code", "Код", product.code || "", "text", true)}
      ${field("name", "Название", product.name || "", "text", true)}
      ${field("category", "Категория", product.category || "", "text", true)}
      <div class="field"><label>Тип объекта</label><select name="objectTypeId">
        <option value="">Любой тип</option>${types.map(type => `<option value="${escapeHtml(type.id)}"
          ${String(product.objectTypeId || "") === String(type.id) ? "selected" : ""}>${escapeHtml(type.name)}</option>`).join("")}
      </select></div>
      <div class="field"><label>Модель цены</label><select name="pricingMode">
        <option value="fixed" ${mode === "fixed" ? "selected" : ""}>Фиксированная</option>
        <option value="parameterized" ${mode === "parameterized" ? "selected" : ""}>По параметру</option>
      </select></div>
      <div class="field"><label>Параметр расчёта</label><select name="pricingBasis">
        <option value="none" ${product.pricingBasis === "none" ? "selected" : ""}>Не применяется</option>
        ${[["object_value","Стоимость объекта"],["area","Площадь"],["insured_value","Страховая сумма"],["days","Количество дней"],["engine_power","Мощность двигателя"]]
          .map(([value,label]) => `<option value="${value}" ${product.pricingBasis === value ? "selected" : ""}>${label}</option>`).join("")}
      </select></div>
      ${field("basePrice", "Базовая цена, ₽", product.basePrice ?? "0", "number", true)}
      ${field("rate", "Ставка", product.rate ?? "0", "number")}
      ${field("minimumPrice", "Минимальная премия, ₽", product.minimumPrice ?? "0", "number")}
      <div class="field"><label>Доступен клиентам</label><select name="active">
        <option value="true" ${product.active !== false ? "selected" : ""}>Да</option>
        <option value="false" ${product.active === false ? "selected" : ""}>Нет</option>
      </select></div>
      <div class="field span-2"><label>Описание</label><textarea name="description" maxlength="1000">${escapeHtml(product.description || "")}</textarea></div>
    </div>`;
  }

  async function catalogPage() {
    const [products, types] = await Promise.all([api("/products"), api("/object-types")]);
    const canEdit = ["admin", "ceo"].includes(state.user.role);
    const rows = products.map(product => `<tr>
      <td><span class="primary-cell">${escapeHtml(product.name)}</span><span class="secondary-cell">${escapeHtml(product.code)}</span></td>
      <td>${escapeHtml(product.category)}<span class="secondary-cell">${escapeHtml(product.objectTypeName || "Любой объект")}</span></td>
      <td>${escapeHtml(pricingLabel(product))}<span class="secondary-cell">${product.active ? "Доступен" : "Скрыт"}</span></td>
      <td>${canEdit ? `<details><summary>Изменить</summary><form data-form="product-edit" data-id="${escapeHtml(product.id)}"
        class="form-panel client-edit">${productFields(types, product)}
        <button class="button button-primary button-small" type="submit">Сохранить</button></form></details>` : "—"}</td>
    </tr>`).join("");
    const objectTypeRows = types.map(type => `<tr><td>${escapeHtml(type.name)}</td>
      <td>${escapeHtml(type.code)}</td><td>${type.active ? "Активен" : "Скрыт"}</td>
      ${canEdit ? `<td><details><summary>Изменить</summary><form data-form="type-edit" data-id="${escapeHtml(type.id)}"
        class="table-form"><input name="name" required maxlength="120" value="${escapeHtml(type.name)}">
        <input name="description" maxlength="500" value="${escapeHtml(type.description || "")}">
        <select name="active"><option value="true" ${type.active ? "selected" : ""}>Активен</option>
          <option value="false" ${!type.active ? "selected" : ""}>Скрыт</option></select>
        <button class="button button-secondary button-small" type="submit">Сохранить</button></form></details></td>` : ""}</tr>`).join("");
    return `${heading("Каталог страховых продуктов", "Демонстрационные тарифы; фактическая стоимость зависит от условий страховщика.")}
      ${canEdit ? `<details class="accordion"><summary>＋ Добавить продукт</summary><div class="accordion-content">
        <form data-form="product-create" class="form-panel">${productFields(types)}
          <button class="button button-primary" type="submit">Добавить продукт</button></form></div></details>` : ""}
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr><th>Продукт</th><th>Категория</th>
        <th>Цена</th><th>Управление</th></tr></thead><tbody>${rows}</tbody></table>`
        : emptyState("Каталог пуст", "Администратор может добавить продукты страхования.")}</div></section>
      ${canEdit ? `<h2 class="section-title">Справочник объектов</h2>
        <details class="accordion"><summary>＋ Добавить тип объекта</summary><div class="accordion-content">
          <form data-form="type-create" class="form-grid">
            ${field("code", "Код (латиница)", "", "text", true)}
            ${field("name", "Название", "", "text", true)}
            <div class="field span-2"><label>Описание</label><textarea name="description" maxlength="500"></textarea></div>
            <button class="button button-primary" type="submit">Добавить тип</button>
          </form></div></details>
        <section class="table-panel"><div class="table-wrap"><table><thead><tr><th>Тип</th><th>Код</th>
          <th>Состояние</th><th>Управление</th></tr></thead><tbody>${objectTypeRows}</tbody></table></div></section>` : ""}
      <p class="field-help">Цены в каталоге предназначены для учебного демонстрационного расчёта и не являются предложением страховщика.</p>`;
  }

  function applicationActions(item) {
    const next = {
      new: [["in_progress", "Взять в работу"], ["under_review", "На проверку"], ["rejected", "Отклонить"]],
      in_progress: [["under_review", "На проверку"], ["rejected", "Отклонить"]],
      under_review: [["in_progress", "Вернуть в работу"], ["approved", "Одобрить и выдать полис"], ["rejected", "Отклонить"]]
    }[item.status] || [];
    if (!next.length) return "";
    const starts = new Date().toISOString().slice(0, 10);
    const ends = new Date(Date.now() + 365 * 86400000).toISOString().slice(0, 10);
    return `<details class="details-row"><summary>Рассмотреть</summary><form data-form="application-status"
      data-id="${escapeHtml(item.id)}" class="review-form">
      <div class="field"><label>Решение</label><select name="status">${next.map(([value, label]) =>
        `<option value="${value}">${label}</option>`).join("")}</select></div>
      <div class="form-grid review-dates">
        ${field("startsOn", "Начало действия", starts, "date")}
        ${field("endsOn", "Окончание действия", ends, "date")}
        ${field("premium", "Стоимость, ₽", item.estimatedPrice, "number")}
      </div>
      <div class="field"><label>Комментарий клиенту</label><textarea name="managerComment" maxlength="2000"
        placeholder="При отказе укажите причину"></textarea></div>
      <button class="button button-primary button-small" type="submit">Сохранить решение</button>
    </form></details>`;
  }

  async function applicationsPage() {
    const client = state.user.role === "client";
    const [applications, objects, products] = await Promise.all([
      api("/applications"),
      client ? api("/objects") : Promise.resolve([]),
      client ? api("/products") : Promise.resolve([])
    ]);
    const createForm = client ? `<details class="accordion" open><summary>＋ Оформить полис</summary>
      <div class="accordion-content"><form data-form="application-create" class="form-grid">
        <div class="field"><label>Объект страхования</label><select name="objectId" required>
          ${objects.map(item => `<option value="${escapeHtml(item.id)}">${escapeHtml(item.title)} — ${escapeHtml(item.objectTypeName)}</option>`).join("")}
        </select></div>
        <div class="field"><label>Страховой продукт</label><select name="productId" required>
          ${products.map(item => `<option value="${escapeHtml(item.id)}">${escapeHtml(item.name)} · ${escapeHtml(pricingLabel(item))}</option>`).join("")}
        </select></div>
        <div class="field span-2"><label>Комментарий / дополнительные сведения</label>
          <textarea name="clientNote" maxlength="2000"></textarea></div>
        <button class="button button-primary" type="submit" ${objects.length && products.length ? "" : "disabled"}>Отправить заявку</button>
        ${objects.length ? "" : '<span class="field-help">Сначала добавьте объект страхования.</span>'}
      </form></div></details>` : "";
    const rows = applications.map(item => `<tr>
      <td><span class="primary-cell">#${escapeHtml(item.id)} · ${escapeHtml(item.clientName || "Моя заявка")}</span>
        <span class="secondary-cell">${escapeHtml(dateTime(item.createdAt))}</span></td>
      <td>${escapeHtml(item.productName)}<span class="secondary-cell">${escapeHtml(item.category)}</span></td>
      <td>${escapeHtml(item.objectTitle)}<span class="secondary-cell">${escapeHtml(item.objectTypeName)}</span></td>
      <td>${money(item.estimatedPrice)}</td>
      <td>${statusBadge(item.status, applicationStatuses)}
        ${item.policyNumber ? `<span class="secondary-cell">Полис ${escapeHtml(item.policyNumber)}</span>` : ""}</td>
      <td>${escapeHtml(item.managerComment || item.clientNote || "—")}${!client ? applicationActions(item) : ""}</td>
    </tr>`).join("");
    return `${heading(client ? "Заявки на оформление полиса" : "Заявки клиентов",
      client ? "Одна заявка оформляется на один объект и один страховой продукт." : "Обработка, проверка и выдача полисов.")}
      ${createForm}
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr>
        <th>Заявка</th><th>Продукт</th><th>Объект</th><th>Расчёт</th><th>Статус</th><th>Комментарий / решение</th>
      </tr></thead><tbody>${rows}</tbody></table>`
      : emptyState("Заявок пока нет", client ? "Выберите объект и продукт, чтобы оформить полис." : "Заявки клиентов появятся здесь.")}</div></section>`;
  }

  async function policiesPage() {
    const [policies, applications] = await Promise.all([api("/policies"), api("/applications")]);
    const client = state.user.role === "client";
    const total = policies.reduce((sum, item) => sum + Number(item.premium || 0), 0);
    const rows = policies.map(item => `<tr>
      <td><span class="primary-cell">${escapeHtml(item.policyNumber)}</span>
        <span class="secondary-cell">${escapeHtml(item.productName)}</span></td>
      <td>${escapeHtml(item.clientName || "Мой полис")}</td>
      <td>${escapeHtml(item.objectTitle)}<span class="secondary-cell">${escapeHtml(item.objectTypeName)}</span></td>
      <td>${date(item.startsOn)} — ${date(item.endsOn)}</td>
      <td>${money(item.premium)}</td>
      <td>${statusBadge(item.status, policyStatuses)}
        ${!client ? `<button class="button button-secondary button-small" type="button" data-action="renew-policy"
          data-id="${escapeHtml(item.id)}">Продлить</button>` : ""}</td>
    </tr>`).join("");
    return `${heading(client ? "Мои полисы" : "Полисы клиентов",
      "Статус действия определяется по датам начала и окончания страхования.")}
      <section class="grid stats-grid">${statCard("Полисов", policies.length, "Выдано")}
        ${statCard("Общая стоимость", money(total), "Сумма премий по списку")}
        ${statCard("Заявки на полис", applications.length, "Включая ожидающие решения")}
        ${statCard("Продление", "Доступно", "Для клиента через менеджера")}</section>
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr>
        <th>Номер / тип</th><th>Клиент</th><th>Объект</th><th>Срок</th><th>Стоимость</th><th>Статус / действия</th>
      </tr></thead><tbody>${rows}</tbody></table>`
      : emptyState("Полисов пока нет", "Одобренные заявки появятся здесь.")}</div></section>`;
  }

  async function claimsPage() {
    const [claims, policies] = await Promise.all([api("/claims"), api("/policies")]);
    const client = state.user.role === "client";
    const claimForm = client ? `<details class="accordion" open><summary>＋ Подать заявку на выплату</summary>
      <div class="accordion-content"><form data-form="claim-create" class="form-grid">
        <div class="field"><label>Полис</label><select name="policyId" required>
          ${policies.map(item => `<option value="${escapeHtml(item.id)}">${escapeHtml(item.policyNumber)} · ${escapeHtml(item.productName)} (${escapeHtml(policyStatuses[item.status])})</option>`).join("")}
        </select></div>
        <div class="field span-2"><label>Описание происшествия</label>
          <textarea name="description" required minlength="10" maxlength="4000"></textarea></div>
        <button class="button button-primary" type="submit" ${policies.length ? "" : "disabled"}>Отправить на рассмотрение</button>
      </form></div></details>` : "";
    const rows = claims.map(item => `<tr>
      <td><span class="primary-cell">Случай #${escapeHtml(item.id)}</span>
        <span class="secondary-cell">${escapeHtml(dateTime(item.createdAt))}</span></td>
      <td>${escapeHtml(item.policyNumber)}<span class="secondary-cell">${escapeHtml(item.productName)}</span></td>
      <td>${escapeHtml(item.clientName || "Моя заявка")}</td>
      <td class="claim-description">${escapeHtml(item.description)}</td>
      <td>${statusBadge(item.status, claimStatuses)}
        ${item.payoutAmount !== null ? `<span class="secondary-cell">Выплата: ${money(item.payoutAmount)}</span>` : ""}</td>
      <td>${escapeHtml(item.managerComment || "—")}${!client && item.status !== "closed" ? claimActions(item) : ""}</td>
    </tr>`).join("");
    return `${heading(client ? "Страховые случаи" : "Заявки на страховую выплату",
      client ? "Выберите полис и опишите происшествие." : "Проверка заявлений, назначение выплаты и комментариев.")}
      ${claimForm}
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr>
        <th>Заявка</th><th>Полис</th><th>Клиент</th><th>Происшествие</th><th>Статус / сумма</th><th>Комментарий / действия</th>
      </tr></thead><tbody>${rows}</tbody></table>`
      : emptyState("Страховых случаев пока нет", client ? "Здесь будут отображаться ваши заявки на выплату." : "Новые заявления появятся здесь.")}</div></section>`;
  }

  function claimActions(item) {
    const next = item.status === "new" ? [["in_progress", "Взять в работу"], ["closed", "Закрыть"]]
      : [["closed", "Закрыть"]];
    return `<details class="details-row"><summary>Рассмотреть</summary>
      <form data-form="claim-status" data-id="${escapeHtml(item.id)}" class="review-form">
        <div class="field"><label>Статус</label><select name="status">${next.map(([value, label]) =>
          `<option value="${value}">${label}</option>`).join("")}</select></div>
        <div class="field"><label>Сумма выплаты, ₽ (0 — отказ)</label>
          <input name="payoutAmount" type="number" step="0.01" min="0"></div>
        <div class="field"><label>Комментарий клиенту</label><textarea name="managerComment" maxlength="2000"></textarea></div>
        <button class="button button-primary button-small" type="submit">Сохранить</button>
      </form></details>`;
  }

  async function clientsPage() {
    const clients = await api("/clients");
    const rows = clients.map(client => `<tr>
      <td><span class="primary-cell">${escapeHtml(client.fullName)}</span>
        <span class="secondary-cell">${escapeHtml(client.username)}</span></td>
      <td>${client.active ? "Активен" : "Заблокирован"}</td>
      <td>${escapeHtml(client.policyCount)}</td>
      <td>${escapeHtml(client.applicationCount)}</td>
      <td>${escapeHtml(client.claimCount)}</td>
      <td>${money(client.totalPremium)}</td>
    </tr>`).join("");
    return `${heading("Клиенты", "Клиентские учётные записи, полисы и обращения.")}
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr>
        <th>Клиент</th><th>Статус</th><th>Полисы</th><th>Заявки</th><th>Страховые случаи</th><th>Премии</th>
      </tr></thead><tbody>${rows}</tbody></table>` : emptyState("Клиентов пока нет", "После регистрации клиенты отобразятся здесь.")}</div></section>`;
  }

  async function usersPage() {
    const users = await api("/users");
    const roleOptions = state.user.role === "ceo" ? ["client", "manager", "admin"] : ["client"];
    const rows = users.map(user => `<tr class="${user.active ? "" : "user-disabled"}">
      <td><span class="primary-cell">${escapeHtml(user.fullName)}</span><span class="secondary-cell">${escapeHtml(user.username)}</span></td>
      <td><span class="role-pill role-${escapeHtml(user.role)}">${escapeHtml(roles[user.role] || user.role)}</span></td>
      <td>${user.active ? "Активен" : "Заблокирован"}</td>
      <td>${escapeHtml(dateTime(user.createdAt))}</td>
      <td><div class="table-actions">
        ${user.role !== "ceo" ? `<button class="button button-secondary button-small" data-action="toggle-user"
          data-id="${escapeHtml(user.id)}" data-active="${user.active ? "false" : "true"}">
          ${user.active ? "Заблокировать" : "Разблокировать"}</button>` : ""}
        ${state.user.role === "ceo" && user.role !== "ceo" ? `<form data-form="user-role" data-id="${escapeHtml(user.id)}" class="table-form">
          <select name="role">${roleOptions.map(role => `<option value="${role}" ${role === user.role ? "selected" : ""}>${roles[role]}</option>`).join("")}</select>
          <button class="button button-secondary button-small" type="submit">Роль</button></form>` : ""}
        ${user.role !== "ceo" ? `<button class="button button-secondary button-small" data-action="reset-user-password"
          data-id="${escapeHtml(user.id)}">Сбросить пароль</button>` : ""}
      </div></td>
    </tr>`).join("");
    return `${heading("Пользователи", "Создание аккаунтов, блокировка и назначение ролей.")}
      <details class="accordion"><summary>＋ Добавить пользователя</summary><div class="accordion-content">
        <form data-form="user-create" class="form-grid">
          ${field("fullName", "ФИО", "", "text", true)}
          ${field("username", "Логин", "", "text", true)}
          <div class="field"><label>Роль</label><select name="role">${roleOptions.map(role =>
            `<option value="${role}">${roles[role]}</option>`).join("")}</select>
            ${state.user.role === "admin" ? '<span class="field-help">Повышение до менеджера/администратора подтверждает CEO.</span>' : ""}
          </div>
          ${field("password", "Временный пароль (пусто — сгенерировать)", "", "password")}
          <button class="button button-primary" type="submit">Создать</button>
        </form></div></details>
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr>
        <th>Пользователь</th><th>Роль</th><th>Статус</th><th>Создан</th><th>Действия</th>
      </tr></thead><tbody>${rows}</tbody></table>` : emptyState("Пользователей пока нет", "Создайте первую учётную запись.")}</div></section>`;
  }

  async function approvalsPage() {
    const requests = await api("/role-requests?status=pending");
    const rows = requests.map(request => `<tr>
      <td>${escapeHtml(request.fullName)}<span class="secondary-cell">${escapeHtml(request.username)}</span></td>
      <td>${escapeHtml(roles[request.requestedRole] || request.requestedRole)}</td>
      <td>${escapeHtml(dateTime(request.requestedAt))}</td>
      <td><div class="table-actions">
        <button class="button button-primary button-small" data-action="review-role" data-id="${escapeHtml(request.id)}"
          data-decision="approve">Одобрить</button>
        <button class="button button-danger button-small" data-action="review-role" data-id="${escapeHtml(request.id)}"
          data-decision="reject">Отклонить</button></div></td>
    </tr>`).join("");
    return `${heading("Заявки на повышение роли", "Только CEO может утвердить роль менеджера или администратора.")}
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr>
        <th>Пользователь</th><th>Запрошенная роль</th><th>Дата</th><th>Решение</th>
      </tr></thead><tbody>${rows}</tbody></table>` : emptyState("Ожидающих заявок нет", "Новые запросы пользователей появятся здесь.")}</div></section>`;
  }

  async function auditPage() {
    const events = await api("/audit?limit=200");
    const rows = events.map(event => `<tr>
      <td>${escapeHtml(dateTime(event.createdAt))}</td>
      <td>${escapeHtml(event.actorName || event.actorUsername || "Система")}</td>
      <td>${escapeHtml(auditNames[event.action] || event.action)}</td>
      <td>${escapeHtml(event.entityType || "—")}${event.entityId ? ` #${escapeHtml(event.entityId)}` : ""}</td>
      <td>${escapeHtml(event.details || "—")}</td>
    </tr>`).join("");
    return `${heading("Журнал событий", "Записи аудита доступны администраторам и CEO.")}
      <section class="table-panel"><div class="table-wrap">${rows ? `<table><thead><tr>
        <th>Дата</th><th>Пользователь</th><th>Событие</th><th>Объект</th><th>Подробности</th>
      </tr></thead><tbody>${rows}</tbody></table>` : emptyState("Записей пока нет", "События работы сервиса появятся здесь.")}</div></section>`;
  }

  function accountPage() {
    const requestNotice = state.user.role === "client" && state.user.roleRequestStatus === "pending"
      ? `<div class="notice">Запрос на роль «${escapeHtml(roles[state.user.requestedRole] || state.user.requestedRole)}» ожидает решения CEO.</div>` : "";
    const canRequestRole = state.user.role === "client" && state.user.roleRequestStatus !== "pending";
    return `${heading("Мой профиль", "Управляйте личными данными и безопасностью аккаунта.")}
      ${requestNotice}
      ${state.user.mustChangePassword ? '<div class="notice">Перед продолжением смените временный пароль.</div>' : ""}
      <section class="form-panel account-info-panel">
        <h2>Личные данные</h2>
        <p><strong>Логин:</strong> ${escapeHtml(state.user.username)} ·
          <strong>Роль:</strong> ${escapeHtml(roles[state.user.role] || state.user.role)}</p>
        <form data-form="profile" class="form-grid">
          ${field("fullName", "ФИО", state.user.fullName, "text", true)}
          <div class="form-actions"><button class="button button-primary" type="submit">Сохранить ФИО</button></div>
        </form>
      </section>
      ${canRequestRole ? `<section class="form-panel account-info-panel"><h2>Запросить повышение роли</h2>
        <form data-form="role-request" class="form-grid"><div class="field"><label>Новая роль</label>
          <select name="requestedRole"><option value="manager">Менеджер</option><option value="admin">Администратор</option></select>
        </div><button class="button button-secondary" type="submit">Отправить CEO</button></form></section>` : ""}
      <section class="form-panel account-info-panel"><h2>Сменить пароль</h2>
        <form data-form="password" class="grid">
          ${passwordField("current-password", "currentPassword", "Текущий пароль", "current-password")}
          ${passwordField("new-password", "newPassword", "Новый пароль (12–128 символов)", "new-password", 12)}
          ${passwordField("confirm-new-password", "confirmPassword", "Повторите новый пароль", "new-password", 12)}
          <button class="button button-primary" type="submit">Сменить пароль</button>
        </form></section>`;
  }

  function payloadWithDetails(form) {
    const values = Object.fromEntries(new FormData(form));
    const details = {};
    for (const [key, value] of Object.entries(values)) {
      if (!key.startsWith("detail.")) continue;
      const name = key.slice("detail.".length);
      if (value !== "") {
        const element = form.elements.namedItem(key);
        details[name] = element?.type === "number" ? Number(value) : value.trim();
      }
      delete values[key];
    }
    values.details = details;
    return values;
  }

  function productPayload(form) {
    const values = Object.fromEntries(new FormData(form));
    values.objectTypeId = values.objectTypeId ? Number(values.objectTypeId) : null;
    values.basePrice = Number(values.basePrice);
    values.rate = Number(values.rate || 0);
    values.minimumPrice = Number(values.minimumPrice || 0);
    values.active = values.active === "true";
    return values;
  }

  async function handleSubmit(form) {
    const values = Object.fromEntries(new FormData(form));
    const id = form.dataset.id;
    switch (form.dataset.form) {
      case "login": {
        const user = await api("/auth/login", { method: "POST", body: values });
        state.user = user; state.view = "dashboard"; shell(); return;
      }
      case "register": {
        if (values.password !== values.confirmPassword) throw new Error("Пароли не совпадают");
        const user = await api("/auth/register", { method: "POST", body: values });
        state.user = user; state.view = "dashboard"; shell();
        notify(values.requestedRole === "client"
          ? "Аккаунт клиента создан."
          : "Аккаунт создан. Запрос на повышение роли отправлен CEO.");
        return;
      }
      case "object-create":
        await api("/objects", { method: "POST", body: payloadWithDetails(form) });
        notify("Объект добавлен."); state.view = "objects"; await renderView(); return;
      case "object-edit":
        await api(`/objects/${id}`, { method: "PUT", body: payloadWithDetails(form) });
        notify("Данные объекта сохранены."); await renderView(); return;
      case "type-create":
        await api("/object-types", { method: "POST", body: values });
        notify("Тип объекта добавлен."); await renderView(); return;
      case "type-edit":
        values.active = values.active === "true";
        await api(`/object-types/${id}`, { method: "PUT", body: values });
        notify("Справочник объектов обновлён."); await renderView(); return;
      case "product-create":
        await api("/products", { method: "POST", body: productPayload(form) });
        notify("Страховой продукт добавлен."); await renderView(); return;
      case "product-edit":
        await api(`/products/${id}`, { method: "PUT", body: productPayload(form) });
        notify("Страховой продукт сохранён."); await renderView(); return;
      case "application-create":
        values.objectId = Number(values.objectId); values.productId = Number(values.productId);
        {
          const result = await api("/applications", { method: "POST", body: values });
          notify(`Заявка отправлена. Учебный расчёт: ${money(result.estimatedPrice)}.`);
          state.view = "applications"; await renderView(); return;
        }
      case "application-status":
        if (values.status === "approved") {
          values.premium = Number(values.premium);
          if (!values.startsOn || !values.endsOn || !Number.isFinite(values.premium)) {
            throw new Error("Для выдачи полиса заполните даты и стоимость.");
          }
        } else {
          delete values.startsOn; delete values.endsOn; delete values.premium;
        }
        await api(`/applications/${id}/status`, { method: "PATCH", body: values });
        notify("Решение по заявке сохранено."); await renderView(); return;
      case "claim-create":
        values.policyId = Number(values.policyId);
        await api("/claims", { method: "POST", body: values });
        notify("Заявка на выплату отправлена."); await renderView(); return;
      case "claim-status":
        if (values.payoutAmount !== "") values.payoutAmount = Number(values.payoutAmount);
        else delete values.payoutAmount;
        await api(`/claims/${id}/status`, { method: "PATCH", body: values });
        notify("Статус страхового случая сохранён."); await renderView(); return;
      case "user-create":
        if (!values.password) delete values.password;
        {
          const created = await api("/users", { method: "POST", body: values });
          if (created.temporaryPassword) {
            window.alert(`Временный пароль для ${values.username} (показывается один раз):\n${created.temporaryPassword}`);
          }
          notify("Пользователь добавлен."); await renderView(); return;
        }
      case "user-role":
        await api(`/users/${id}/role`, { method: "PATCH", body: { role: values.role } });
        notify("Роль пользователя обновлена."); await renderView(); return;
      case "profile":
        await api("/auth/profile", { method: "PATCH", body: values });
        state.user.fullName = values.fullName.trim();
        notify("ФИО обновлено."); shell(); return;
      case "password":
        if (values.newPassword !== values.confirmPassword) throw new Error("Новые пароли не совпадают");
        await api("/auth/change-password", { method: "POST", body: values });
        state.user.mustChangePassword = false;
        notify("Пароль изменён."); shell(); return;
      case "role-request":
        await api("/role-requests", { method: "POST", body: values });
        state.user.requestedRole = values.requestedRole;
        state.user.roleRequestStatus = "pending";
        notify("Запрос отправлен CEO."); shell(); return;
      default:
        return;
    }
  }

  async function handleClick(button) {
    const action = button.dataset.action;
    if (button.dataset.view) {
      state.view = button.dataset.view;
      shell();
      return;
    }
    switch (action) {
      case "show-register": showLogin("", "register"); return;
      case "show-login": showLogin(); return;
      case "toggle-password": {
        const input = document.getElementById(button.dataset.target);
        if (!input) return;
        const visible = input.type === "password";
        input.type = visible ? "text" : "password";
        button.textContent = visible ? "Скрыть" : "Показать";
        button.setAttribute("aria-label", visible ? "Скрыть пароль" : "Показать пароль");
        button.setAttribute("aria-pressed", String(visible));
        return;
      }
      case "logout":
        await api("/auth/logout", { method: "POST", body: {} });
        state.user = null; showLogin(); return;
      case "refresh": renderView(); return;
      case "delete-object":
        if (!window.confirm("Удалить объект? Объекты, связанные с заявками, удалить нельзя.")) return;
        await api(`/objects/${button.dataset.id}`, { method: "DELETE" });
        notify("Объект удалён."); await renderView(); return;
      case "renew-policy":
        if (!window.confirm("Создать заявку на продление этого полиса?")) return;
        await api(`/policies/${button.dataset.id}/renew`, { method: "POST", body: {} });
        notify("Заявка на продление создана."); state.view = "applications"; shell(); return;
      case "toggle-user":
        await api(`/users/${button.dataset.id}/active`, {
          method: "PATCH", body: { active: button.dataset.active === "true" }
        });
        notify("Статус аккаунта обновлён."); await renderView(); return;
      case "reset-user-password": {
        if (!window.confirm("Сбросить пароль? Активные сессии пользователя будут отозваны.")) return;
        const result = await api(`/users/${button.dataset.id}/reset-password`, { method: "POST", body: {} });
        window.alert(`Временный пароль (показывается один раз):\n${result.temporaryPassword}`);
        await renderView(); return;
      }
      case "review-role": {
        const id = button.dataset.id;
        const decision = button.dataset.decision;
        const note = decision === "reject" ? window.prompt("Причина отказа (необязательно):") || "" : "";
        await api(`/role-requests/${id}/${decision}`, { method: "POST", body: { note } });
        notify(decision === "approve" ? "Роль одобрена." : "Заявка отклонена.");
        await renderView(); return;
      }
      default: return;
    }
  }

  app.addEventListener("click", event => {
    const button = event.target.closest("button");
    if (!button || state.busy) return;
    if (button.dataset.action || button.dataset.view) {
      state.busy = true;
      handleClick(button).catch(error => notify(error.message, true))
        .finally(() => { state.busy = false; });
    }
  });

  app.addEventListener("submit", event => {
    const form = event.target.closest("form[data-form]");
    if (!form || state.busy) return;
    event.preventDefault();
    state.busy = true;
    handleSubmit(form).catch(error => {
      const local = form.querySelector(".form-error");
      if (local) local.textContent = error.message;
      else notify(error.message, true);
    }).finally(() => { state.busy = false; });
  });

  app.addEventListener("change", event => {
    const select = event.target.closest("select[data-object-type-selector]");
    if (!select) return;
    const target = document.getElementById(select.dataset.target);
    if (target) target.innerHTML = detailsFields(select.value);
  });

  async function start() {
    try {
      state.user = await api("/auth/me");
      state.view = state.user.mustChangePassword ? "account" : "dashboard";
      shell();
    } catch {
      showLogin();
    }
  }

  start();
})();
