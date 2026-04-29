const app = document.getElementById("app");
const toastRoot = document.getElementById("toast-root");
const confirmDialog = document.getElementById("confirm-dialog");
const confirmTitle = document.getElementById("confirm-title");
const confirmMessage = document.getElementById("confirm-message");

window.addEventListener("error", (event) => {
  console.error("Global error:", event.error || event.message);
});

window.addEventListener("unhandledrejection", (event) => {
  console.error("Unhandled promise rejection:", event.reason);
});

const state = {
  isLoggedIn: false,
  route: "login",
  webSource: "网页",
  savedMarkdown: 0,
  checkinDate: "",
  sidebarCollapsed: localStorage.getItem("researchOsSidebarCollapsed") === "1",
  theme: localStorage.getItem("researchOsTheme") || "light",
  notifications: [],
  notificationUnreadCount: 0,
  notificationsOpen: false,
  profileMenuOpen: false,
  preferencesOpen: false,
  securityOpen: false,
  clockDriftMs: 0,
  clockTimerId: null,
  history: {
    research: [
      { text: "肿瘤免疫微环境", time: "10:24" },
      { text: "single-cell T cell exhaustion", time: "09:48" }
    ],
    web: [
      { text: "网页: 文献管理工具", time: "10:12" }
    ]
  },
  knowledgeFolders: [
    { id: 1, name: "免疫学", count: 12 },
    { id: 2, name: "肿瘤代谢", count: 8 },
    { id: 3, name: "蛋白组学", count: 5 }
  ],
  knowledgeFiles: [
    { id: 1, folderId: 1, name: "T Cell Review.pdf", type: "PDF", status: "已索引" },
    { id: 2, folderId: 2, name: "Metabolism Notes.md", type: "MD", status: "已索引" },
    { id: 3, folderId: 3, name: "Proteomics Matrix.xlsx", type: "XLSX", status: "处理中" }
  ],
  tasks: [
    { id: 1, title: "整理论文关键词", done: false },
    { id: 2, title: "完成知识库分层", done: true },
    { id: 3, title: "补充Bio助手问题集", done: false }
  ],
  token: localStorage.getItem("researchOsToken") || "",
  currentUser: null,
  preferences: { theme: "light", notificationsEnabled: true, timezone: "Asia/Shanghai" },
  researchPapers: [],
  research: {
    activeSessionId: null,
    sessions: [],
    cards: [],
    filters: { dateRangeDays: null, keywordFilter: "" },
    mindMapNodes: [],
    detailCache: {},
    drawer: {
      open: false,
      type: "",
      title: "",
      loading: false,
      items: [],
      total: 0
    }
  },
  currentWebSearchId: null,
  currentFocusSessionId: null,
  pomodoro: {
    seconds: 25 * 60,
    running: false,
    timerId: null
  }
};

const DEFAULT_API_BASE = window.location.protocol === "file:"
  ? "http://localhost:8092/api/v1"
  : `${window.location.origin}/api/v1`;
const API_BASE = localStorage.getItem("researchOsApiBase") || DEFAULT_API_BASE;

function absoluteApiUrl(path) {
  if (!path) return "";
  if (/^https?:\/\//i.test(path) || path.startsWith("data:")) return path;
  const apiUrl = new URL(API_BASE, window.location.href);
  return new URL(path, apiUrl.origin).toString();
}

function setTheme(theme, persistRemote = false) {
  const next = theme === "dark" ? "dark" : "light";
  state.theme = next;
  localStorage.setItem("researchOsTheme", next);
  document.documentElement.dataset.theme = next;
  if (persistRemote && state.isLoggedIn) {
    apiRequest("/me/preferences", {
      method: "PUT",
      body: JSON.stringify({ theme: next, notificationsEnabled: state.preferences.notificationsEnabled })
    }).then((data) => {
      state.preferences = data;
    }).catch((error) => toast(error.message));
  }
}

function applySidebarPreference() {
  localStorage.setItem("researchOsSidebarCollapsed", state.sidebarCollapsed ? "1" : "0");
}

function beijingNow() {
  return new Date(Date.now() + (state.clockDriftMs || 0));
}

function formatBeijingTime(value, options = { hour: "2-digit", minute: "2-digit" }) {
  const date = value ? new Date(value) : beijingNow();
  const safe = Number.isNaN(date.getTime()) ? beijingNow() : date;
  return safe.toLocaleString("zh-CN", { ...options, timeZone: "Asia/Shanghai" });
}

function syncClockDisplay() {
  const clock = document.getElementById("clock");
  if (clock) clock.textContent = formatBeijingTime(null, { hour: "2-digit", minute: "2-digit", second: "2-digit" });
  const status = document.getElementById("status-last-update");
  if (status) status.textContent = formatBeijingTime();
}

async function syncServerClock() {
  try {
    const data = await apiRequest("/system/time");
    if (data?.epochMillis) {
      state.clockDriftMs = Number(data.epochMillis) - Date.now();
    }
  } catch (_) {
    state.clockDriftMs = 0;
  }
  syncClockDisplay();
}

function escapeHtml(value) {
  return String(value ?? "")
    .replaceAll("&", "&amp;")
    .replaceAll("<", "&lt;")
    .replaceAll(">", "&gt;")
    .replaceAll("\"", "&quot;")
    .replaceAll("'", "&#39;");
}

const routes = [
  { id: "research", label: "学术调研", icon: "book", badge: "5" },
  { id: "knowledge", label: "知识库", icon: "database", badge: "25" },
  { id: "web-search", label: "网页搜索", icon: "search", badge: "MD" },
  { id: "ai-tools", label: "AI服务", icon: "spark", badge: "3" },
  { id: "planner", label: "研究计划", icon: "calendar", badge: "今日" },
  { id: "relax", label: "放松一下", icon: "coffee", badge: "" },
  { id: "profile", label: "个人主页", icon: "user", badge: "" }
];

const pageCopy = {
  research: ["学术调研", "论文搜索、思维导图、快速总结、一键入库和历史搜索"],
  knowledge: ["知识库", "管理文件夹与文档，围绕知识库完成搜索、总结和问答"],
  "web-search": ["网页搜索", "基于抖音、小红书和网页搜索生成Markdown结果"],
  "ai-tools": ["AI服务", "外部工具、提示词优化和Bio生物医学助手"],
  planner: ["研究计划", "番茄钟、定时计时、计划列表、日历和打卡"],
  relax: ["放松一下", "看你八字和今天吃什么"],
  profile: ["个人主页", "编辑资料、上传头像、关联微信/飞书和退出登录"]
};

const iconPaths = {
  arrow: '<path d="M5 12h14"/><path d="m13 6 6 6-6 6"/>',
  book: '<path d="M4 19.5A2.5 2.5 0 0 1 6.5 17H20"/><path d="M4 4.5A2.5 2.5 0 0 1 6.5 2H20v20H6.5A2.5 2.5 0 0 1 4 19.5z"/>',
  calendar: '<path d="M8 2v4"/><path d="M16 2v4"/><rect x="3" y="4" width="18" height="18" rx="2"/><path d="M3 10h18"/>',
  check: '<path d="m20 6-11 11-5-5"/>',
  chevron: '<path d="m9 18 6-6-6-6"/>',
  clock: '<circle cx="12" cy="12" r="9"/><path d="M12 7v5l3 2"/>',
  close: '<path d="M18 6 6 18"/><path d="m6 6 12 12"/>',
  coffee: '<path d="M17 8h1a4 4 0 1 1 0 8h-1"/><path d="M3 8h14v7a4 4 0 0 1-4 4H7a4 4 0 0 1-4-4Z"/><path d="M6 2v3"/><path d="M10 2v3"/><path d="M14 2v3"/>',
  database: '<ellipse cx="12" cy="5" rx="8" ry="3"/><path d="M4 5v6c0 1.7 3.6 3 8 3s8-1.3 8-3V5"/><path d="M4 11v6c0 1.7 3.6 3 8 3s8-1.3 8-3v-6"/>',
  download: '<path d="M12 3v12"/><path d="m7 10 5 5 5-5"/><path d="M5 21h14"/>',
  edit: '<path d="M12 20h9"/><path d="M16.5 3.5a2.1 2.1 0 0 1 3 3L7 19l-4 1 1-4Z"/>',
  filter: '<path d="M3 4h18l-7 8v6l-4 2v-8Z"/>',
  folder: '<path d="M3 7a2 2 0 0 1 2-2h5l2 2h7a2 2 0 0 1 2 2v8a2 2 0 0 1-2 2H5a2 2 0 0 1-2-2Z"/>',
  grid: '<rect x="3" y="3" width="7" height="7"/><rect x="14" y="3" width="7" height="7"/><rect x="14" y="14" width="7" height="7"/><rect x="3" y="14" width="7" height="7"/>',
  link: '<path d="M10 13a5 5 0 0 0 7.54.54l2-2a5 5 0 0 0-7.07-7.07l-1.14 1.14"/><path d="M14 11a5 5 0 0 0-7.54-.54l-2 2a5 5 0 0 0 7.07 7.07l1.14-1.14"/>',
  menu: '<path d="M4 6h16"/><path d="M4 12h16"/><path d="M4 18h16"/>',
  moon: '<path d="M21 12.8A9 9 0 1 1 11.2 3 7 7 0 0 0 21 12.8z"/>',
  plus: '<path d="M12 5v14"/><path d="M5 12h14"/>',
  refresh: '<path d="M21 12a9 9 0 0 1-9 9 9.8 9.8 0 0 1-6.7-2.7"/><path d="M3 12a9 9 0 0 1 9-9c2.4 0 4.6.9 6.3 2.5"/><path d="M3 19v-5h5"/><path d="M21 5v5h-5"/>',
  save: '<path d="M19 21H5a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2h11l5 5v11a2 2 0 0 1-2 2Z"/><path d="M17 21v-8H7v8"/><path d="M7 3v5h8"/>',
  search: '<circle cx="11" cy="11" r="7"/><path d="m21 21-4.3-4.3"/>',
  spark: '<path d="M13 2 3 14h8l-1 8 10-12h-8Z"/>',
  sun: '<circle cx="12" cy="12" r="4"/><path d="M12 2v2"/><path d="M12 20v2"/><path d="m4.93 4.93 1.41 1.41"/><path d="m17.66 17.66 1.41 1.41"/><path d="M2 12h2"/><path d="M20 12h2"/><path d="m6.34 17.66-1.41 1.41"/><path d="m19.07 4.93-1.41 1.41"/>',
  trash: '<path d="M3 6h18"/><path d="M8 6V4h8v2"/><path d="M19 6l-1 14H6L5 6"/><path d="M10 11v5"/><path d="M14 11v5"/>',
  upload: '<path d="M12 16V4"/><path d="m7 9 5-5 5 5"/><path d="M5 20h14"/>',
  user: '<path d="M20 21a8 8 0 0 0-16 0"/><circle cx="12" cy="7" r="4"/>'
};

function icon(name) {
  return `<svg class="icon" viewBox="0 0 24 24" aria-hidden="true">${iconPaths[name] || iconPaths.grid}</svg>`;
}

async function apiRequest(path, options = {}) {
  const headers = { ...(options.headers || {}) };
  if (!(options.body instanceof FormData)) headers["Content-Type"] = "application/json";
  if (state.token) headers.Authorization = `Bearer ${state.token}`;
  let response;
  try {
    response = await fetch(`${API_BASE}${path}`, { ...options, headers });
  } catch (error) {
    throw new Error(`Failed to connect backend: ${API_BASE}`);
  }
  const payload = await response.json().catch(() => ({ success: false, message: "Service response format error" }));
  if (!response.ok || payload.success === false) {
    if (response.status === 401) {
      localStorage.removeItem("researchOsToken");
      state.token = "";
      state.isLoggedIn = false;
    }
    throw new Error(payload.message || "Request failed");
  }
  return payload.data;
}

function normalizeFile(file) {
  return {
    id: file.id,
    folderId: file.folderId,
    name: file.name,
    type: file.fileType || file.type || "FILE",
    status: file.status || "INDEXED"
  };
}

function normalizeFolder(folder) {
  return {
    id: folder.id,
    name: folder.name,
    count: folder.fileCount || folder.count || 0
  };
}

function normalizeTask(task) {
  return {
    id: task.id,
    title: task.title,
    done: task.done === true || task.done === 1
  };
}

function normalizeTime(value) {
  if (!value) return shortTime();
  return formatBeijingTime(value);
}

async function loadInitialData() {
  const [me, preferences, notifications, folders, files, tasks, webHistory, researchData, checkins] = await Promise.allSettled([
    apiRequest("/me"),
    apiRequest("/me/preferences"),
    apiRequest("/notifications"),
    apiRequest("/knowledge/folders"),
    apiRequest("/knowledge/files"),
    apiRequest("/planner/tasks"),
    apiRequest("/web-search/history"),
    apiRequest("/research/dashboard"),
    apiRequest("/planner/checkins")
  ]);

  if (me.status === "fulfilled") state.currentUser = me.value.profile;
  if (preferences.status === "fulfilled") {
    state.preferences = preferences.value;
    setTheme(preferences.value.theme || state.theme);
  } else {
    setTheme(state.theme);
  }
  if (notifications.status === "fulfilled") {
    state.notifications = notifications.value.items || [];
    state.notificationUnreadCount = notifications.value.unreadCount || 0;
  }
  if (folders.status === "fulfilled") state.knowledgeFolders = folders.value.map(normalizeFolder);
  if (files.status === "fulfilled") state.knowledgeFiles = files.value.map(normalizeFile);
  if (tasks.status === "fulfilled") state.tasks = tasks.value.map(normalizeTask);
  if (webHistory.status === "fulfilled") {
    state.history.web = webHistory.value.map((item) => ({ text: `${item.source}: ${item.queryText}`, time: normalizeTime(item.createdAt) })).slice(0, 8);
    state.savedMarkdown = webHistory.value.filter((item) => item.saved === true || item.saved === 1).length;
  }
  if (researchData.status === "fulfilled") {
    applyResearchDashboard(researchData.value);
  }
  if (checkins.status === "fulfilled" && checkins.value.length) {
    state.checkinDate = checkins.value[0].checkinDate || "";
  }
  await syncServerClock();
}

async function refreshKnowledge() {
  const [folders, files] = await Promise.all([apiRequest("/knowledge/folders"), apiRequest("/knowledge/files")]);
  state.knowledgeFolders = folders.map(normalizeFolder);
  state.knowledgeFiles = files.map(normalizeFile);
}

async function refreshPlanner() {
  const tasks = await apiRequest("/planner/tasks");
  state.tasks = tasks.map(normalizeTask);
}

async function refreshResearchDashboard() {
  const data = await apiRequest("/research/dashboard");
  applyResearchDashboard(data);
}

function applyResearchDashboard(data) {
  state.history.research = (data.searches || []).map((item) => ({ text: item.queryText, time: normalizeTime(item.createdAt) })).slice(0, 8);
  state.researchPapers = data.papers || [];
  state.research.activeSessionId = data.activeSession?.id || null;
  state.research.sessions = data.sessions || [];
  state.research.cards = data.cards || [];
  state.research.mindMapNodes = data.mindMapNodes || [];
  state.research.filters = {
    dateRangeDays: data.activeSession?.dateRangeDays || null,
    keywordFilter: data.activeSession?.keywordFilter || ""
  };
}

async function init() {
  window.addEventListener("hashchange", syncRouteFromHash);
  window.addEventListener("keydown", handleKeys);
  setTheme(state.theme);
  if (!state.clockTimerId) {
    state.clockTimerId = setInterval(syncClockDisplay, 1000);
  }
  if (state.token) {
    state.isLoggedIn = true;
    try {
      await loadInitialData();
    } catch (error) {
      toast(error.message);
    }
  }
  syncRouteFromHash();
  render();
}

function syncRouteFromHash() {
  const hash = window.location.hash.replace("#", "");
  if (!state.isLoggedIn) {
    state.route = "login";
    return;
  }
  state.route = routes.some((route) => route.id === hash) ? hash : "research";
}

function setRoute(routeId) {
  state.route = routeId;
  window.location.hash = routeId;
  render();
}

function render() {
  if (!state.isLoggedIn || state.route === "login") {
    renderLogin();
    return;
  }
  try {
    renderShell();
  } catch (error) {
    console.error("Render shell failed", error);
    app.innerHTML = `
      <main style="padding:24px;font-family:Arial,sans-serif">
        <h2>UI render failed</h2>
        <pre style="white-space:pre-wrap;background:#f4f4f4;padding:12px;border-radius:8px">${String(error && error.stack ? error.stack : error)}</pre>
      </main>
    `;
  }
}

function renderLogin() {
  app.innerHTML = `
    <main class="login">
      <nav class="marketing-nav" aria-label="Research OS">
        <a class="brand-mark" href="#">
          <span class="mark"></span>
          <span>ResearchKit</span>
        </a>
        <div class="marketing-links">
          <button class="link-button" data-login>Research</button>
          <button class="link-button" data-login>Knowledge</button>
          <button class="link-button" data-login>Planner</button>
          <button class="link-button" data-login>Docs</button>
        </div>
        <div class="marketing-actions">
          <button class="link-button" data-login>Sign In</button>
          <button class="button button-dark" data-login>Get Started</button>
        </div>
      </nav>
      <section class="hero" aria-labelledby="hero-title">
        <div class="hero-badge"><span class="confetti"></span><span>AI-powered research workspace</span></div>
        <h1 id="hero-title">Build consistent research <span>systems</span> at scale</h1>
        <p class="hero-copy">Create, maintain, and scale your academic workflow from papers to knowledge bases, AI services, planning, and personal research records.</p>
        <div class="hero-actions">
          <button class="button button-dark" data-login>Start Free Trial ${icon("arrow")}</button>
          <button class="button" data-login>${icon("search")} Watch Demo</button>
        </div>
        <div class="hero-map" aria-hidden="true">
          <span class="spark-dot dot-a"></span>
          <span class="spark-dot dot-b"></span>
          <span class="spark-dot dot-c"></span>
          <span class="spark-dot dot-d"></span>
          <span class="spark-dot dot-e"></span>
          <span class="spark-dot dot-f"></span>
          <span class="spark-dot dot-g"></span>
          <span class="node-line line-a"></span>
          <span class="node-line line-b"></span>
          <span class="node-line line-c"></span>
          <span class="node-line line-d"></span>
          <div class="hub"></div>
          <article class="float-card card-button" style="--d:0s"><h3>Button</h3><div class="ghost-line dark"></div><div class="ghost-line"></div></article>
          <article class="float-card card-docs" style="--d:.22s"><h3>Docs</h3><div class="ghost-line"></div><div class="ghost-line"></div><div class="ghost-line"></div></article>
          <article class="float-card card-versions" style="--d:.44s"><h3>Versions</h3><div class="version-list"><span><i class="dot"></i>v2.1.0</span><span><i class="dot" style="--c:var(--yellow)"></i>v2.0.5</span></div></article>
          <article class="float-card card-colors" style="--d:.66s"><h3>Colors</h3><div class="swatches">${["#070711", "#ececf0", "#dfe0e7", "#d7d7df", "#df2440", "#ff6b0a", "#069d92", "#0f5263"].map((color) => `<span class="swatch" style="--c:${color}"></span>`).join("")}</div></article>
          <article class="float-card card-icons" style="--d:.88s"><h3>Icons</h3><div class="swatches">${["#c8c8ce", "#aaaab1", "#8b8b92", "#6b6b72"].map((color) => `<span class="swatch" style="--c:${color}"></span>`).join("")}</div></article>
          <article class="float-card card-components" style="--d:1.1s"><h3>Components</h3><div class="ghost-line dark" style="width:12px"></div><div class="ghost-line"></div><div class="ghost-line"></div></article>
          <article class="float-card card-type" style="--d:1.32s"><h3>Typography</h3><div class="ghost-line dark"></div><div class="ghost-line dark" style="width:70%"></div></article>
        </div>
      </section>
      <div class="grain"></div>
    </main>
  `;
  document.querySelectorAll("[data-login]").forEach((button) => {
    button.addEventListener("click", async () => {
      try {
        const data = await apiRequest("/auth/login", {
          method: "POST",
          body: JSON.stringify({ username: "admin", password: "admin123" })
        });
        state.token = data.token;
        localStorage.setItem("researchOsToken", data.token);
        state.isLoggedIn = true;
        state.currentUser = data.user?.profile || null;
        await loadInitialData();
        toast("登录成功");
        setRoute("research");
      } catch (error) {
        toast(error.message);
      }
    });
  });
}

function renderShell() {
  const nav = routes
    .map((route) => `
      <button class="nav-item ${state.route === route.id ? "active" : ""}" data-route="${route.id}">
        ${icon(route.icon)}
        <span>${route.label}</span>
        ${route.badge ? `<span class="badge ${route.id === "research" ? "red" : route.id === "planner" ? "green" : ""}">${route.badge}</span>` : "<span></span>"}
      </button>
    `)
    .join("");

  app.innerHTML = `
    <div class="app-shell">
      <section class="workspace-top">
        <div class="product-lockup">
          <button class="hamburger" data-action="nav">${icon("menu")}</button>
          <div class="product-icon">${icon("book")}</div>
          <div>
            <div class="product-name">Research OS</div>
            <div class="product-subtitle">Academic Research Platform</div>
          </div>
        </div>
        <label class="global-search">
          ${icon("search")}
          <input id="global-query" placeholder="Search papers, files, tools, plans..." />
          <kbd>⌘ K</kbd>
        </label>
        <div class="status-cluster">
          <span class="clock" id="clock">${new Date().toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit" })}</span>
          <div class="toggle-group">
            <button class="button button-icon" data-action="theme-light" title="日间">${icon("sun")}</button>
            <button class="button button-icon" data-action="theme-dark" title="夜间">${icon("moon")}</button>
          </div>
          <button class="button button-icon" data-action="notify" title="通知">${icon("spark")}</button>
          <div class="user-block">
            <span class="avatar">R</span>
            <div>
              <div class="user-name">Research Admin</div>
              <div class="user-role">Administrator</div>
            </div>
          </div>
        </div>
      </section>
      <div class="workbench">
        <aside class="sidebar">
          <div class="nav-head">
            <div class="nav-title-row">
              <h2>Navigation</h2>
              <button class="button button-icon" data-action="nav-collapse" title="折叠">${icon("chevron")}</button>
            </div>
            <p>Manage your research operations</p>
          </div>
          <nav class="nav-list" aria-label="主导航">${nav}</nav>
          <section class="side-section">
            <h3>Quick Actions</h3>
            <div class="quick-list">
              <button class="quick-action" data-route="research" data-toast="已打开论文搜索">${icon("search")}<span>论文搜索</span></button>
              <button class="quick-action" data-route="knowledge" data-toast="已打开知识库总结">${icon("database")}<span>知识库总结</span></button>
              <button class="quick-action" data-route="ai-tools" data-toast="已打开提示词优化">${icon("spark")}<span>提示词优化</span></button>
              <button class="quick-action" data-route="planner" data-toast="已打开研究打卡">${icon("check")}<span>研究打卡</span></button>
            </div>
          </section>
          <section class="status-card">
            <strong><i class="dot"></i>System Status</strong>
            <p>All systems operational<br />Last update: ${new Date().toLocaleTimeString("zh-CN", { hour: "2-digit", minute: "2-digit" })}</p>
          </section>
        </aside>
        <main class="main-view" id="main-view">${buildPage(state.route)}</main>
      </div>
    </div>
  `;

  wireShell();
  wirePageHandlers();
}

function buildPage(route) {
  if (route === "research") return researchPage();
  if (route === "knowledge") return knowledgePage();
  if (route === "web-search") return webSearchPage();
  if (route === "ai-tools") return aiToolsPage();
  if (route === "planner") return plannerPage();
  if (route === "relax") return relaxPage();
  if (route === "profile") return profilePage();
  return researchPage();
}

function pageHeader(route, tools = "") {
  const [title, copy] = pageCopy[route];
  return `
    <header class="page-header">
      <div>
        <h1>${title}</h1>
        <p>${copy}</p>
      </div>
      <div class="header-tools">${tools}</div>
    </header>
  `;
}

function metricStrip(items) {
  return `<section class="metric-strip">${items.map((item) => `
    <article class="metric-card">
      <div class="metric-top">
        <span class="metric-icon" style="--c:${item.color}">${icon(item.icon)}</span>
        <span class="metric-delta ${item.down ? "down" : ""}">${item.delta}</span>
      </div>
      <div class="metric-value">${item.value}</div>
      <div class="metric-label">${item.label}</div>
      <div class="metric-note">${item.note}</div>
      <div class="progress"><span style="--w:${item.progress}"></span></div>
    </article>
  `).join("")}</section>`;
}

function contextPanel(title, rows) {
  const safeRows = Array.isArray(rows) ? rows : [];
  const content = safeRows.length
    ? safeRows.map((row) => {
        const left = Array.isArray(row) ? row[0] : row?.left ?? "";
        const right = Array.isArray(row) ? row[1] : row?.right ?? "";
        return `<div class="list-row"><strong>${left}</strong><small>${right}</small></div>`;
      }).join("")
    : '<div class="empty">No data</div>';

  return `
    <aside class="side-panel">
      <article class="side-block">
        <h3>${title}</h3>
        <div class="list">${content}</div>
      </article>
    </aside>
  `;
}

function researchPage() {
  const papers = state.researchPapers.length
    ? state.researchPapers.map((paper) => ({
        id: paper.id,
        title: paper.title,
        source: paper.source || paper.journal || "Academic",
        status: paper.status || "PENDING"
      }))
    : [
        { id: 1, title: "Single-cell atlas of immune response", source: "Nature 2025", status: "已读 72%" },
        { id: 2, title: "Knowledge-guided biomedical model", source: "NeurIPS 2025", status: "待总结" },
        { id: 3, title: "Tumor metabolism under therapy pressure", source: "Cell 2024", status: "可入库" }
      ];

  return `
    ${pageHeader("research", `
      <button class="button">${icon("calendar")}Last 7 days</button>
      <button class="button">${icon("filter")}Filters</button>
      <button class="button" data-action="refresh">${icon("refresh")}Refresh</button>
      <button class="button button-primary" data-action="research-search">${icon("plus")}New Search</button>
    `)}
    ${metricStrip([
      { icon: "search", color: "var(--blue)", value: "245", label: "论文结果", note: "records indexed", delta: "↑ 3.3%", progress: "78%" },
      { icon: "grid", color: "var(--green)", value: "18", label: "思维导图节点", note: "active relations", delta: "↑ 13.5%", progress: "42%" },
      { icon: "spark", color: "var(--teal)", value: "42", label: "快速总结", note: "ready to review", delta: "↑ 5.3%", progress: "55%" },
      { icon: "database", color: "var(--violet)", value: "31", label: "已加入知识库", note: "knowledge items", delta: "↑ 8.3%", progress: "64%" },
      { icon: "clock", color: "var(--red)", value: "5", label: "历史搜索", note: "recent queries", delta: "↓ 2.6%", progress: "28%", down: true }
    ])}
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header">
          <div class="panel-title">${icon("book")}论文搜索与研究地图</div>
          <div class="toolbar">
            <button class="segment active">All Papers</button>
            <button class="segment">Reviewed</button>
            <button class="segment">To Knowledge</button>
          </div>
        </div>
        <div class="panel-body">
          <div class="search-row">
            <input class="input" id="research-query" placeholder="输入关键词，例如 single-cell immunity" />
            <button class="button button-primary" id="research-search-btn">${icon("search")}搜索</button>
            <button class="button" id="research-summary-btn">${icon("spark")}快速总结</button>
          </div>
          <div class="split-work">
            <div>
              <div class="table-wrap">
                <table class="table">
                  <thead><tr><th>标题</th><th>来源</th><th>状态</th><th>操作</th></tr></thead>
                  <tbody>
                    ${papers.map((paper) => `
                      <tr>
                        <td>${paper.title}</td>
                        <td>${paper.source}</td>
                        <td>${paper.status}</td>
                        <td class="table-actions">
                          <button class="button mini-button" data-act="summarize" data-id="${paper.id}">${icon("spark")}总结</button>
                          <button class="button mini-button" data-act="add-kb" data-id="${paper.id}">${icon("database")}入库</button>
                        </td>
                      </tr>
                    `).join("")}
                  </tbody>
                </table>
              </div>
              <div class="mind-map" style="margin-top:18px">
                <span class="map-pin" style="left:18%;top:42%">${icon("book")}</span>
                <span class="map-node" style="left:16%;top:60%">T cells</span>
                <span class="map-pin" style="left:48%;top:28%">${icon("database")}</span>
                <span class="map-node" style="left:42%;top:46%">Microenvironment</span>
                <span class="map-pin" style="left:72%;top:50%">${icon("spark")}</span>
                <span class="map-node" style="left:69%;top:68%">Therapy</span>
                <div class="map-legend">
                  <h4>Mind map</h4>
                  <p class="muted">主题关系围绕免疫细胞、代谢通路与治疗压力展开。</p>
                </div>
              </div>
            </div>
            <aside class="side-panel">
              <div class="side-block">
                <h3>历史搜索</h3>
                <div class="list" id="research-history">${renderResearchHistory()}</div>
              </div>
              <div class="side-block">
                <h3>快速总结队列</h3>
                <div class="list">
                  <div class="list-row"><strong>T cell exhaustion</strong><small>3 min</small></div>
                  <div class="list-row"><strong>Metabolic shift</strong><small>8 min</small></div>
                </div>
              </div>
            </aside>
          </div>
        </div>
      </article>
      ${contextPanel("Research Queue", [
        ["免疫微环境", "12 papers"],
        ["单细胞分析", "8 papers"],
        ["临床证据", "5 papers"]
      ])}
    </section>
  `;
}

function renderResearchHistory() {
  const history = Array.isArray(state.history?.research) ? state.history.research : [];
  if (!history.length) return '<div class="empty">No research history</div>';
  return history
    .map((item) => `<div class="list-row"><strong>${item.text}</strong><small>${item.time || ""}</small></div>`)
    .join("");
}

function knowledgePage() {
  const folderRows = state.knowledgeFolders.map((folder) => `
    <div class="list-row">
      <div>
        <input class="input" data-folder-name="${folder.id}" value="${folder.name}" />
        <small>${folder.count} files</small>
      </div>
      <div class="table-actions">
        <button class="button mini-button" data-act="rename-folder" data-id="${folder.id}">${icon("edit")}命名</button>
        <button class="button mini-button button-danger" data-act="delete-folder" data-id="${folder.id}">${icon("trash")}删除</button>
      </div>
    </div>
  `).join("");

  const fileRows = state.knowledgeFiles.map((file) => `
    <tr>
      <td><input type="checkbox" data-file-check value="${file.id}" /></td>
      <td>${file.name}</td>
      <td>${file.type}</td>
      <td>${file.status}</td>
      <td><button class="button mini-button button-danger" data-act="delete-file" data-id="${file.id}">${icon("trash")}删除</button></td>
    </tr>
  `).join("");

  return `
    ${pageHeader("knowledge", `
      <button class="button" id="summarize-kb">${icon("spark")}知识库总结</button>
      <button class="button button-primary" id="upload-file">${icon("upload")}上传</button>
      <button class="button button-danger" id="batch-delete">${icon("trash")}批量删除</button>
    `)}
    ${metricStrip([
      { icon: "folder", color: "var(--blue)", value: state.knowledgeFolders.length, label: "知识库文件夹", note: "managed folders", delta: "↑ 2", progress: "38%" },
      { icon: "database", color: "var(--green)", value: state.knowledgeFiles.length, label: "知识库文件", note: "indexed files", delta: "↑ 4", progress: "62%" },
      { icon: "search", color: "var(--teal)", value: "19", label: "知识库搜索", note: "queries today", delta: "↑ 9.1%", progress: "45%" },
      { icon: "spark", color: "var(--violet)", value: "7", label: "知识库总结", note: "generated notes", delta: "↑ 3", progress: "51%" },
      { icon: "book", color: "var(--orange)", value: "11", label: "知识库问答", note: "answers", delta: "↑ 6.4%", progress: "72%" }
    ])}
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header">
          <div class="panel-title">${icon("database")}知识库工作台</div>
          <div class="toolbar">
            <input class="input" id="folder-name" placeholder="新增文件夹名" style="width:180px" />
            <button class="button" id="add-folder">${icon("plus")}增加</button>
            <input class="input" id="upload-name" placeholder="上传文件名" style="width:210px" />
          </div>
        </div>
        <div class="panel-body">
          <div class="split-work">
            <div>
              <div class="table-wrap">
                <table class="table">
                  <thead><tr><th></th><th>文件名</th><th>类型</th><th>状态</th><th>操作</th></tr></thead>
                  <tbody>${fileRows || '<tr><td colspan="5">暂无文件</td></tr>'}</tbody>
                </table>
              </div>
              <div class="search-row" style="grid-template-columns:minmax(240px,1fr) auto auto;margin-top:18px">
                <input class="input" id="kb-search" placeholder="搜索知识点" />
                <button class="button" id="search-kb">${icon("search")}搜索</button>
                <button class="button button-primary" id="ask-kb">${icon("book")}基于知识库询问</button>
              </div>
              <textarea class="textarea" id="kb-question" placeholder="输入问题，例如：总结T细胞耗竭相关机制"></textarea>
              <div class="empty" id="kb-answer" style="margin-top:14px">答案将在这里生成。</div>
            </div>
            <aside class="side-panel">
              <div class="side-block">
                <h3>文件夹</h3>
                <div class="list">${folderRows || '<div class="empty">暂无文件夹</div>'}</div>
              </div>
              <div class="side-block">
                <h3>搜索结果</h3>
                <p class="muted" id="kb-search-result">暂无结果。</p>
              </div>
            </aside>
          </div>
        </div>
      </article>
      ${contextPanel("Recent Files", state.knowledgeFiles.map((file) => [file.name, file.status]))}
    </section>
  `;
}

function webSearchPage() {
  const sources = ["抖音", "小红书", "网页"].map((source) =>
    `<button class="segment ${state.webSource === source ? "active" : ""}" data-source="${source}">${source}</button>`
  ).join("");

  return `
    ${pageHeader("web-search", `
      <button class="button" id="web-save-btn">${icon("save")}保存</button>
      <button class="button">${icon("filter")}Filters</button>
      <button class="button button-primary" id="web-search-btn">${icon("search")}搜索</button>
    `)}
    ${metricStrip([
      { icon: "search", color: "var(--blue)", value: "68", label: "搜索结果", note: "from selected source", delta: "↑ 4.2%", progress: "61%" },
      { icon: "save", color: "var(--green)", value: state.savedMarkdown, label: "已保存", note: "markdown notes", delta: "↑ 1", progress: "32%" },
      { icon: "clock", color: "var(--teal)", value: state.history.web.length, label: "历史搜索", note: "recent activity", delta: "↑ 2", progress: "48%" },
      { icon: "grid", color: "var(--orange)", value: "3", label: "搜索来源", note: "Douyin, Redbook, Web", delta: "0", progress: "100%" },
      { icon: "download", color: "var(--violet)", value: "MD", label: "返回格式", note: "structured answer", delta: "ready", progress: "76%" }
    ])}
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header">
          <div class="panel-title">${icon("search")}多源搜索</div>
          <div class="segmented">${sources}</div>
        </div>
        <div class="panel-body">
          <div class="search-row">
            <input class="input" id="web-query" placeholder="输入搜索主题" />
            <button class="button button-primary" id="web-run">${icon("search")}搜索</button>
            <button class="button" id="web-save-inline">${icon("save")}保存</button>
          </div>
          <div id="web-result" class="markdown"># ${state.webSource} 搜索结果

## 主题
等待输入搜索主题

## 要点
- 结果将以Markdown格式呈现
- 可保存到历史记录
- 可继续沉淀到研究工作流</div>
        </div>
      </article>
      ${contextPanel("Search History", state.history.web.map((item) => [item.text, item.time]))}
    </section>
  `;
}

function aiToolsPage() {
  return `
    ${pageHeader("ai-tools", `
      <button class="button">${icon("link")}工具列表</button>
      <button class="button button-primary" id="optimize-prompt">${icon("spark")}优化提示词</button>
    `)}
    ${metricStrip([
      { icon: "link", color: "var(--blue)", value: "12", label: "外部工具", note: "available links", delta: "↑ 2", progress: "64%" },
      { icon: "spark", color: "var(--green)", value: "34", label: "提示词优化", note: "prompts refined", delta: "↑ 12.8%", progress: "72%" },
      { icon: "book", color: "var(--teal)", value: "Bio", label: "生物医学助手", note: "assistant active", delta: "online", progress: "84%" },
      { icon: "clock", color: "var(--orange)", value: "9", label: "今日请求", note: "assistant calls", delta: "↑ 3", progress: "40%" },
      { icon: "database", color: "var(--violet)", value: "6", label: "关联知识", note: "linked files", delta: "↑ 2", progress: "55%" }
    ])}
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header">
          <div class="panel-title">${icon("spark")}AI服务控制台</div>
        </div>
        <div class="panel-body">
          <div class="tool-grid">
            <a class="tool-tile" href="https://openai.com/" target="_blank" rel="noreferrer">${icon("link")}<h3>工具列表</h3><p class="muted">外部网页工具入口</p></a>
            <a class="tool-tile" href="https://pubmed.ncbi.nlm.nih.gov/" target="_blank" rel="noreferrer">${icon("book")}<h3>PubMed</h3><p class="muted">生物医学文献入口</p></a>
            <a class="tool-tile" href="https://scholar.google.com/" target="_blank" rel="noreferrer">${icon("search")}<h3>Scholar</h3><p class="muted">学术搜索入口</p></a>
          </div>
          <div class="split-work" style="margin-top:22px">
            <div>
              <textarea class="textarea" id="prompt-origin" placeholder="输入原始提示词"></textarea>
              <textarea class="textarea" id="prompt-result" placeholder="优化后提示词" readonly style="margin-top:12px"></textarea>
            </div>
            <aside class="side-block">
              <h3>Bio生物医学助手</h3>
              <textarea class="textarea" id="bio-question" placeholder="输入生物医学问题"></textarea>
              <button class="button button-primary" id="ask-bio" style="margin-top:12px">${icon("book")}提问</button>
              <p class="muted" id="bio-answer" style="margin-top:12px">等待问题输入。</p>
            </aside>
          </div>
        </div>
      </article>
      ${contextPanel("Tool Status", [["工具列表", "外部网页"], ["提示词优化", "Ready"], ["Bio助手", "Online"]])}
    </section>
  `;
}

function plannerPage() {
  const minutes = Math.floor(state.pomodoro.seconds / 60).toString().padStart(2, "0");
  const seconds = (state.pomodoro.seconds % 60).toString().padStart(2, "0");
  const tasks = state.tasks.map((task) => `
    <div class="list-row">
      <label><input type="checkbox" data-task-check value="${task.id}" ${task.done ? "checked" : ""} /> ${task.title}</label>
      <span class="badge ${task.done ? "green" : ""}">${task.done ? "已完成" : "进行中"}</span>
    </div>
  `).join("");

  return `
    ${pageHeader("planner", `
      <button class="button" id="timer-toggle">${icon(state.pomodoro.running ? "clock" : "plus")}${state.pomodoro.running ? "暂停" : "开始"}</button>
      <button class="button" id="timer-reset">${icon("refresh")}重置</button>
      <button class="button button-primary" id="checkin-btn">${icon("check")}打卡</button>
    `)}
    ${metricStrip([
      { icon: "clock", color: "var(--blue)", value: `${minutes}:${seconds}`, label: "番茄钟", note: "focus timer", delta: state.pomodoro.running ? "running" : "ready", progress: "66%" },
      { icon: "calendar", color: "var(--green)", value: "7", label: "日历计划", note: "days scheduled", delta: "↑ 2", progress: "48%" },
      { icon: "check", color: "var(--teal)", value: state.tasks.filter((task) => task.done).length, label: "已完成任务", note: "done items", delta: "↑ 1", progress: "42%" },
      { icon: "grid", color: "var(--orange)", value: state.tasks.length, label: "工作计划list", note: "total tasks", delta: "↑ 3", progress: "58%" },
      { icon: "spark", color: "var(--violet)", value: state.checkinDate ? "1" : "0", label: "今日打卡", note: state.checkinDate || "not checked", delta: state.checkinDate ? "done" : "pending", progress: state.checkinDate ? "100%" : "18%" }
    ])}
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header">
          <div class="panel-title">${icon("calendar")}研究节奏</div>
          <div class="toolbar">
            <input class="input" id="new-task" placeholder="新增任务" style="width:240px" />
            <button class="button button-primary" id="add-task">${icon("plus")}添加</button>
          </div>
        </div>
        <div class="panel-body">
          <div class="split-work">
            <div>
              <div class="timer-display">${minutes}:${seconds}</div>
              <div class="list" style="margin-top:24px">${tasks || '<div class="empty">暂无任务</div>'}</div>
            </div>
            <aside class="side-panel">
              <div class="side-block">
                <h3>定时 / 计时</h3>
                <input class="input" type="time" id="timer-at" />
                <input class="input" type="date" id="checkin-date" style="margin-top:10px" />
              </div>
              <div class="side-block">
                <h3>日历</h3>
                <div class="calendar">${Array.from({ length: 35 }, (_, i) => `<span class="${i === 15 ? "today" : i === 16 && state.checkinDate ? "checked" : ""}">${i + 1}</span>`).join("")}</div>
              </div>
              <div class="side-block">
                <h3>打卡</h3>
                <p class="muted" id="checkin-result">${state.checkinDate ? `${state.checkinDate} 打卡成功` : "尚未打卡"}</p>
              </div>
            </aside>
          </div>
        </div>
      </article>
      ${contextPanel("Plan Queue", state.tasks.map((task) => [task.title, task.done ? "Done" : "Active"]))}
    </section>
  `;
}

function relaxPage() {
  return `
    ${pageHeader("relax", `
      <button class="button button-primary" id="food-btn">${icon("coffee")}今天吃什么</button>
    `)}
    ${metricStrip([
      { icon: "calendar", color: "var(--blue)", value: "八字", label: "看你八字", note: "date based tool", delta: "ready", progress: "41%" },
      { icon: "coffee", color: "var(--green)", value: "餐食", label: "今天吃什么", note: "daily choice", delta: "ready", progress: "53%" },
      { icon: "clock", color: "var(--teal)", value: "2", label: "放松工具", note: "available", delta: "0", progress: "68%" },
      { icon: "check", color: "var(--orange)", value: "1", label: "今日建议", note: "generated", delta: "↑ 1", progress: "35%" },
      { icon: "spark", color: "var(--violet)", value: "轻量", label: "系统状态", note: "low effort", delta: "stable", progress: "64%" }
    ])}
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header"><div class="panel-title">${icon("coffee")}放松工具</div></div>
        <div class="panel-body">
          <div class="split-work">
            <div class="side-block">
              <h3>看你八字</h3>
              <input class="input" id="bazi-input" placeholder="出生日期，例如 1998-06-12" />
              <button class="button button-primary" id="bazi-btn" style="margin-top:12px">${icon("calendar")}查看</button>
              <p class="muted" id="bazi-result" style="margin-top:14px">输入后查看结果。</p>
            </div>
            <div class="side-block">
              <h3>今天吃什么？</h3>
              <button class="button button-primary" id="food-inline">${icon("coffee")}给我建议</button>
              <p class="muted" id="food-result" style="margin-top:14px">点击按钮随机推荐。</p>
            </div>
          </div>
        </div>
      </article>
      ${contextPanel("Relax Log", [["看你八字", "Ready"], ["今天吃什么", "Ready"]])}
    </section>
  `;
}

function profilePage() {
  const profile = state.currentUser || {};
  const avatarUrl = absoluteApiUrl(profile.avatarUrl || "");
  const avatarStyle = avatarUrl ? " style=\"background-image:url(" + avatarUrl.replace(/[\"()]/g, "") + ");background-size:cover;background-position:center\"" : "";
  const displayName = escapeHtml(profile.displayName || "Research Admin");
  const bio = escapeHtml(profile.bio || profile.researchDirection || "\u80bf\u7624\u514d\u75ab\u3001\u5355\u7ec6\u80de\u5206\u6790\u3001\u77e5\u8bc6\u5e93\u9a71\u52a8\u7814\u7a76\u6d41\u7a0b\u3002");
  const avatarName = avatarUrl ? "\u5df2\u4e0a\u4f20\u5934\u50cf" : "\u672a\u9009\u62e9\u6587\u4ef6";

  return `
    ${pageHeader("profile", `
      <button class="button button-primary" id="save-profile">${icon("save")}\u4fdd\u5b58</button>
      <button class="button button-danger" data-action="logout">${icon("close")}\u9000\u51fa\u767b\u5f55</button>
    `)}
    ${metricStrip([
      { icon: "user", color: "var(--blue)", value: "1", label: "\u4e2a\u4eba\u8d44\u6599", note: "editable profile", delta: "active", progress: "76%" },
      { icon: "upload", color: "var(--green)", value: "\u5934\u50cf", label: "\u4e0a\u4f20\u5934\u50cf", note: "avatar upload", delta: "ready", progress: "62%" },
      { icon: "link", color: "var(--teal)", value: "2", label: "\u8d26\u53f7\u5173\u8054", note: "wechat / feishu", delta: "ready", progress: "45%" },
      { icon: "save", color: "var(--orange)", value: "\u4fdd\u5b58", label: "\u8d44\u6599\u4fdd\u5b58", note: "profile save", delta: "ready", progress: "50%" },
      { icon: "close", color: "var(--red)", value: "\u9000\u51fa", label: "\u9000\u51fa\u767b\u5f55", note: "account sign out", delta: "secure", progress: "28%" }
    ])}
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header"><div class="panel-title">${icon("user")}\u8d26\u6237\u8bbe\u7f6e</div></div>
        <div class="panel-body">
          <div class="profile-grid">
            <div>
              <div class="profile-avatar" id="profile-avatar-preview"${avatarStyle}>${avatarUrl ? "" : "R"}</div>
              <div class="form-grid" style="margin-top:22px">
                <label>\u6635\u79f0<input class="input" id="profile-name" value="${displayName}" /></label>
                <label>\u5934\u50cf\u6587\u4ef6<input class="input" id="profile-avatar-name" value="${avatarName}" readonly /></label>
                <input id="profile-avatar-file" type="file" accept="image/jpeg,image/png,image/webp,image/gif" style="display:none" />
                <label class="full">\u7814\u7a76\u65b9\u5411<textarea class="textarea" id="profile-bio">${bio}</textarea></label>
              </div>
              <div class="toolbar" style="margin-top:16px">
                <button class="button" id="upload-avatar">${icon("upload")}\u4e0a\u4f20\u5934\u50cf</button>
                <button class="button button-primary" id="save-profile-inline">${icon("save")}\u4fdd\u5b58</button>
              </div>
            </div>
            <aside class="side-panel">
              <div class="side-block">
                <h3>\u5173\u8054\u8d26\u53f7</h3>
                <div class="list">
                  <div class="list-row"><strong>\u5fae\u4fe1</strong><button class="button mini-button" id="connect-wechat">${icon("link")}\u5173\u8054</button></div>
                  <div class="list-row"><strong>\u98de\u4e66</strong><button class="button mini-button" id="connect-feishu">${icon("link")}\u5173\u8054</button></div>
                </div>
              </div>
              <div class="side-block">
                <h3>\u767b\u5f55\u72b6\u6001</h3>
                <button class="button button-danger" id="logout-profile">${icon("close")}\u9000\u51fa\u767b\u5f55</button>
              </div>
            </aside>
          </div>
        </div>
      </article>
      ${contextPanel("Account", [["\u8d44\u6599\u7f16\u8f91", "Ready"], ["\u5fae\u4fe1", "\u672a\u5173\u8054"], ["\u98de\u4e66", "\u672a\u5173\u8054"]])}
    </section>
  `;
}
function wireShell() {
  document.querySelectorAll("[data-route]").forEach((button) => {
    button.addEventListener("click", () => {
      const target = button.dataset.route;
      if (button.dataset.toast) toast(button.dataset.toast);
      setRoute(target);
    });
  });

  document.querySelectorAll("[data-action='logout']").forEach((button) => {
    button.addEventListener("click", logout);
  });

  const globalQuery = document.getElementById("global-query");
  globalQuery?.addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
      const query = globalQuery.value.trim();
      if (!query) return toast("请输入搜索内容");
      toast(`已搜索：${query}`);
    }
  });

  document.querySelectorAll("[data-action='compact'], [data-action='nav'], [data-action='nav-collapse'], [data-action='theme-light'], [data-action='theme-dark'], [data-action='notify'], [data-action='refresh']").forEach((button) => {
    button.addEventListener("click", () => toast("操作已执行"));
  });
}

function wirePageHandlers() {
  if (state.route === "research") wireResearch();
  if (state.route === "knowledge") wireKnowledge();
  if (state.route === "web-search") wireWebSearch();
  if (state.route === "ai-tools") wireAiTools();
  if (state.route === "planner") wirePlanner();
  if (state.route === "relax") wireRelax();
  if (state.route === "profile") wireProfile();
}

function wireResearch() {
  const runSearch = async () => {
    const input = document.getElementById("research-query");
    const query = input?.value.trim();
    if (!query) return toast("请输入关键词");
    try {
      const data = await apiRequest("/research/search", {
        method: "POST",
        body: JSON.stringify({ queryText: query })
      });
      state.researchPapers = data.papers || [];
      state.history.research.unshift({ text: query, time: shortTime() });
      state.history.research = state.history.research.slice(0, 8);
      toast("论文搜索完成");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  };

  document.getElementById("research-search-btn")?.addEventListener("click", runSearch);
  document.querySelector("[data-action='research-search']")?.addEventListener("click", runSearch);
  document.getElementById("research-summary-btn")?.addEventListener("click", () => toast("请选择表格中的论文进行总结"));
  document.querySelectorAll("[data-act='summarize']").forEach((button) => button.addEventListener("click", async () => {
    try {
      const data = await apiRequest(`/research/papers/${button.dataset.id}/summarize`, { method: "POST" });
      toast("快速总结已生成");
      console.info("Paper summary", data.summaryMd);
    } catch (error) {
      toast(error.message);
    }
  }));
  document.querySelectorAll("[data-act='add-kb']").forEach((button) => button.addEventListener("click", async () => {
    try {
      await apiRequest(`/research/papers/${button.dataset.id}/add-to-knowledge`, { method: "POST" });
      await refreshKnowledge();
      toast("已加入知识库");
    } catch (error) {
      toast(error.message);
    }
  }));
}

function wireKnowledge() {
  document.getElementById("add-folder")?.addEventListener("click", async () => {
    const input = document.getElementById("folder-name");
    const name = input.value.trim();
    if (!name) return toast("请输入文件夹名");
    try {
      await apiRequest("/knowledge/folders", { method: "POST", body: JSON.stringify({ name }) });
      await refreshKnowledge();
      toast("文件夹已增加");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });

  document.querySelectorAll("[data-act='rename-folder']").forEach((button) => {
    button.addEventListener("click", async () => {
      const id = Number(button.dataset.id);
      const input = document.querySelector(`[data-folder-name="${id}"]`);
      if (!input.value.trim()) return toast("文件夹名不能为空");
      try {
        await apiRequest(`/knowledge/folders/${id}`, { method: "PUT", body: JSON.stringify({ name: input.value.trim() }) });
        await refreshKnowledge();
        toast("文件夹已命名");
        renderShell();
      } catch (error) {
        toast(error.message);
      }
    });
  });

  document.querySelectorAll("[data-act='delete-folder']").forEach((button) => {
    button.addEventListener("click", async () => {
      const ok = await confirmAction("删除文件夹", "确认删除该知识库文件夹？");
      if (!ok) return;
      const id = Number(button.dataset.id);
      try {
        await apiRequest(`/knowledge/folders/${id}`, { method: "DELETE" });
        await refreshKnowledge();
        toast("文件夹已删除");
        renderShell();
      } catch (error) {
        toast(error.message);
      }
    });
  });

  document.getElementById("upload-file")?.addEventListener("click", async () => {
    const input = document.getElementById("upload-name");
    const name = input.value.trim();
    if (!name) return toast("请输入上传文件名");
    try {
      await apiRequest("/knowledge/files", { method: "POST", body: JSON.stringify({ name }) });
      await refreshKnowledge();
      toast("上传成功");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });

  document.querySelectorAll("[data-act='delete-file']").forEach((button) => {
    button.addEventListener("click", async () => {
      const ok = await confirmAction("删除文件", "确认删除该知识库文件？");
      if (!ok) return;
      const id = Number(button.dataset.id);
      try {
        await apiRequest(`/knowledge/files/${id}`, { method: "DELETE" });
        await refreshKnowledge();
        toast("文件已删除");
        renderShell();
      } catch (error) {
        toast(error.message);
      }
    });
  });

  document.getElementById("batch-delete")?.addEventListener("click", async () => {
    const ids = Array.from(document.querySelectorAll("[data-file-check]:checked")).map((input) => Number(input.value));
    if (!ids.length) return toast("请先勾选文件");
    const ok = await confirmAction("批量删除", `确认删除 ${ids.length} 个文件？`);
    if (!ok) return;
    try {
      await apiRequest("/knowledge/files/batch-delete", { method: "POST", body: JSON.stringify({ ids }) });
      await refreshKnowledge();
      toast("批量删除完成");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });

  document.getElementById("search-kb")?.addEventListener("click", async () => {
    const query = document.getElementById("kb-search").value.trim();
    if (!query) return toast("请输入搜索词");
    try {
      const data = await apiRequest("/knowledge/search", { method: "POST", body: JSON.stringify({ queryText: query }) });
      document.getElementById("kb-search-result").textContent = `匹配到与“${query}”相关的 ${data.matches.length} 条内容。`;
    } catch (error) {
      toast(error.message);
    }
  });

  document.getElementById("summarize-kb")?.addEventListener("click", async () => {
    try {
      const data = await apiRequest("/knowledge/summary", { method: "POST" });
      const result = document.getElementById("kb-search-result");
      if (result) result.textContent = data.summaryMd;
      toast("知识库总结完成");
    } catch (error) {
      toast(error.message);
    }
  });

  document.getElementById("ask-kb")?.addEventListener("click", async () => {
    const question = document.getElementById("kb-question").value.trim();
    if (!question) return toast("请输入问题");
    try {
      const data = await apiRequest("/knowledge/ask", { method: "POST", body: JSON.stringify({ question }) });
      document.getElementById("kb-answer").textContent = data.answerMd;
    } catch (error) {
      toast(error.message);
    }
  });
}

function wireWebSearch() {
  document.querySelectorAll("[data-source]").forEach((button) => {
    button.addEventListener("click", () => {
      state.webSource = button.dataset.source;
      renderShell();
    });
  });

  const run = async () => {
    const query = document.getElementById("web-query")?.value.trim();
    if (!query) return toast("请输入搜索主题");
    try {
      const data = await apiRequest("/web-search", {
        method: "POST",
        body: JSON.stringify({ source: state.webSource, queryText: query })
      });
      state.currentWebSearchId = data.searchId;
      const result = document.getElementById("web-result");
      result.textContent = data.resultMd;
      state.history.web.unshift({ text: `${state.webSource}: ${query}`, time: shortTime() });
      state.history.web = state.history.web.slice(0, 8);
      toast("网页搜索完成");
    } catch (error) {
      toast(error.message);
    }
  };

  document.getElementById("web-run")?.addEventListener("click", run);
  document.getElementById("web-search-btn")?.addEventListener("click", run);
  document.getElementById("web-save-btn")?.addEventListener("click", saveMarkdown);
  document.getElementById("web-save-inline")?.addEventListener("click", saveMarkdown);
}

async function saveMarkdown() {
  if (!state.currentWebSearchId) return toast("请先完成一次网页搜索");
  try {
    await apiRequest(`/web-search/${state.currentWebSearchId}/save-markdown`, { method: "POST" });
    state.savedMarkdown += 1;
    toast("Markdown结果已保存");
    renderShell();
  } catch (error) {
    toast(error.message);
  }
}

function wireAiTools() {
  const optimize = async () => {
    const input = document.getElementById("prompt-origin");
    const output = document.getElementById("prompt-result");
    const value = input?.value.trim();
    if (!value) return toast("请输入原始提示词");
    try {
      const data = await apiRequest("/ai/prompt/optimize", {
        method: "POST",
        body: JSON.stringify({ originalPrompt: value })
      });
      output.value = data.optimizedPrompt;
      toast("提示词已优化");
    } catch (error) {
      toast(error.message);
    }
  };

  document.getElementById("optimize-prompt")?.addEventListener("click", optimize);
  document.getElementById("ask-bio")?.addEventListener("click", async () => {
    const question = document.getElementById("bio-question").value.trim();
    if (!question) return toast("请输入问题");
    try {
      const data = await apiRequest("/ai/bio/ask", {
        method: "POST",
        body: JSON.stringify({ question })
      });
      document.getElementById("bio-answer").textContent = data.answerMd;
    } catch (error) {
      toast(error.message);
    }
  });
}

function wirePlanner() {
  document.getElementById("timer-toggle")?.addEventListener("click", async () => {
    try {
      if (!state.pomodoro.running) {
        const data = await apiRequest("/planner/focus/start", {
          method: "POST",
          body: JSON.stringify({ plannedSeconds: state.pomodoro.seconds })
        });
        state.currentFocusSessionId = data.id;
        state.pomodoro.running = true;
        state.pomodoro.timerId = setInterval(tickTimer, 1000);
      } else {
        clearInterval(state.pomodoro.timerId);
        state.pomodoro.running = false;
        if (state.currentFocusSessionId) {
          await apiRequest(`/planner/focus/${state.currentFocusSessionId}/finish`, {
            method: "POST",
            body: JSON.stringify({ actualSeconds: 25 * 60 - state.pomodoro.seconds })
          });
        }
      }
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });

  document.getElementById("timer-reset")?.addEventListener("click", () => {
    clearInterval(state.pomodoro.timerId);
    state.pomodoro.running = false;
    state.pomodoro.seconds = 25 * 60;
    renderShell();
  });

  document.getElementById("add-task")?.addEventListener("click", async () => {
    const title = document.getElementById("new-task").value.trim();
    if (!title) return toast("请输入任务内容");
    try {
      await apiRequest("/planner/tasks", { method: "POST", body: JSON.stringify({ title }) });
      await refreshPlanner();
      toast("任务已添加");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });

  document.querySelectorAll("[data-task-check]").forEach((checkbox) => {
    checkbox.addEventListener("change", async () => {
      try {
        await apiRequest(`/planner/tasks/${checkbox.value}`, { method: "PUT", body: JSON.stringify({ done: checkbox.checked }) });
        await refreshPlanner();
        renderShell();
      } catch (error) {
        toast(error.message);
      }
    });
  });

  document.getElementById("checkin-btn")?.addEventListener("click", async () => {
    const input = document.getElementById("checkin-date");
    try {
      const data = await apiRequest("/planner/checkins", {
        method: "POST",
        body: JSON.stringify({ checkinDate: input?.value || new Date().toISOString().slice(0, 10) })
      });
      state.checkinDate = data.checkinDate;
      toast("打卡成功");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
}

function tickTimer() {
  if (state.pomodoro.seconds <= 0) {
    clearInterval(state.pomodoro.timerId);
    state.pomodoro.running = false;
    if (state.currentFocusSessionId) {
      apiRequest(`/planner/focus/${state.currentFocusSessionId}/finish`, {
        method: "POST",
        body: JSON.stringify({ actualSeconds: 25 * 60 })
      }).catch((error) => toast(error.message));
    }
    toast("番茄钟已完成");
    renderShell();
    return;
  }
  state.pomodoro.seconds -= 1;
  const display = document.querySelector(".timer-display");
  if (display) {
    const minutes = Math.floor(state.pomodoro.seconds / 60).toString().padStart(2, "0");
    const seconds = (state.pomodoro.seconds % 60).toString().padStart(2, "0");
    display.textContent = `${minutes}:${seconds}`;
  }
}

function wireRelax() {
  document.getElementById("bazi-btn")?.addEventListener("click", async () => {
    const date = document.getElementById("bazi-input").value.trim();
    if (!date) return toast("请输入出生日期");
    try {
      const data = await apiRequest("/relax/bazi", { method: "POST", body: JSON.stringify({ birthDate: date }) });
      document.getElementById("bazi-result").textContent = data.result;
    } catch (error) {
      toast(error.message);
    }
  });

  const recommend = async () => {
    try {
      const data = await apiRequest("/relax/food", { method: "POST" });
      const target = document.getElementById("food-result");
      if (target) target.textContent = `今天建议：${data.result}`;
      toast("已生成餐食建议");
    } catch (error) {
      toast(error.message);
    }
  };

  document.getElementById("food-btn")?.addEventListener("click", recommend);
  document.getElementById("food-inline")?.addEventListener("click", recommend);
}

function wireProfile() {
  const save = async () => {
    const name = document.getElementById("profile-name")?.value.trim();
    if (!name) return toast("\u6635\u79f0\u4e0d\u80fd\u4e3a\u7a7a");
    const bio = document.getElementById("profile-bio")?.value.trim() || "";
    try {
      const data = await apiRequest("/me/profile", {
        method: "PUT",
        body: JSON.stringify({ displayName: name, bio })
      });
      state.currentUser = data.profile;
      toast("\u8d44\u6599\u4fdd\u5b58\u6210\u529f");
    } catch (error) {
      toast(error.message);
    }
  };

  const uploadAvatar = async (file) => {
    if (!file) return;
    if (file.size > 1024 * 1024) return toast("\u5934\u50cf\u6587\u4ef6\u4e0d\u80fd\u8d85\u8fc7 1MB");
    if (!/^image\/(jpeg|png|webp|gif)$/.test(file.type)) return toast("\u5934\u50cf\u4ec5\u652f\u6301 JPG\u3001PNG\u3001WEBP\u3001GIF");

    const form = new FormData();
    form.append("file", file);
    try {
      const data = await apiRequest("/me/avatar", { method: "POST", body: form });
      state.currentUser = { ...(state.currentUser || {}), avatarUrl: data.avatarUrl };
      const input = document.getElementById("profile-avatar-name");
      if (input) input.value = file.name;
      const preview = document.getElementById("profile-avatar-preview");
      if (preview) {
        preview.textContent = "";
        preview.style.backgroundImage = "url(" + absoluteApiUrl(data.avatarUrl).replace(/[\"()]/g, "") + ")";
        preview.style.backgroundSize = "cover";
        preview.style.backgroundPosition = "center";
      }
      toast("\u5934\u50cf\u4e0a\u4f20\u6210\u529f");
    } catch (error) {
      toast(error.message);
    }
  };

  document.getElementById("save-profile")?.addEventListener("click", save);
  document.getElementById("save-profile-inline")?.addEventListener("click", save);

  const fileInput = document.getElementById("profile-avatar-file");
  document.getElementById("upload-avatar")?.addEventListener("click", () => fileInput?.click());
  fileInput?.addEventListener("change", () => uploadAvatar(fileInput.files?.[0]));

  document.getElementById("connect-wechat")?.addEventListener("click", async () => {
    try {
      await apiRequest("/me/oauth/wechat", { method: "POST", body: JSON.stringify({}) });
      toast("\u5fae\u4fe1\u5df2\u5173\u8054");
    } catch (error) {
      toast(error.message);
    }
  });
  document.getElementById("connect-feishu")?.addEventListener("click", async () => {
    try {
      await apiRequest("/me/oauth/feishu", { method: "POST", body: JSON.stringify({}) });
      toast("\u98de\u4e66\u5df2\u5173\u8054");
    } catch (error) {
      toast(error.message);
    }
  });
  document.getElementById("logout-profile")?.addEventListener("click", logout);
}
async function logout() {
  const ok = await confirmAction("退出登录", "确认退出当前账号？");
  if (!ok) return;
  apiRequest("/auth/logout", { method: "POST" }).catch(() => {});
  state.isLoggedIn = false;
  state.token = "";
  localStorage.removeItem("researchOsToken");
  clearInterval(state.pomodoro.timerId);
  state.pomodoro.running = false;
  window.location.hash = "login";
  render();
}

function confirmAction(title, message) {
  confirmTitle.textContent = title;
  confirmMessage.textContent = message;
  confirmDialog.showModal();
  return new Promise((resolve) => {
    confirmDialog.addEventListener(
      "close",
      () => resolve(confirmDialog.returnValue === "confirm"),
      { once: true }
    );
  });
}

function handleKeys(event) {
  if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
    event.preventDefault();
    const input = document.getElementById("global-query");
    if (input) input.focus();
  }
}

function toast(message) {
  const node = document.createElement("div");
  node.className = "toast";
  node.textContent = message;
  toastRoot.append(node);
  setTimeout(() => node.remove(), 2400);
}

function shortTime() {
  return formatBeijingTime();
}

function figmaMark() {
  return `
    <svg viewBox="0 0 24 36" aria-hidden="true">
      <circle cx="8" cy="8" r="5" fill="none" stroke="currentColor" stroke-width="2"/>
      <circle cx="16" cy="8" r="5" fill="none" stroke="currentColor" stroke-width="2"/>
      <circle cx="8" cy="18" r="5" fill="none" stroke="currentColor" stroke-width="2"/>
      <circle cx="16" cy="18" r="5" fill="none" stroke="currentColor" stroke-width="2"/>
      <circle cx="8" cy="28" r="5" fill="none" stroke="currentColor" stroke-width="2"/>
    </svg>
  `;
}

async function refreshNotifications() {
  const data = await apiRequest("/notifications");
  state.notifications = data.items || [];
  state.notificationUnreadCount = data.unreadCount || 0;
}

async function openResearchDrawer(type, title) {
  const card = (state.research.cards || []).find((item) => item.key === type);
  state.research.drawer = {
    open: true,
    type,
    title: title || card?.label || "Details",
    loading: true,
    items: card?.preview || state.research.detailCache[type]?.items || [],
    total: card?.count || state.research.detailCache[type]?.total || 0
  };
  renderShell();
  try {
    const data = await apiRequest(`/research/details?type=${encodeURIComponent(type)}&limit=25&offset=0`);
    state.research.detailCache[type] = data;
    state.research.drawer = {
      ...state.research.drawer,
      loading: false,
      items: data.items || [],
      total: data.total || 0
    };
  } catch (error) {
    state.research.drawer = { ...state.research.drawer, loading: false };
    toast(error.message);
  }
  renderShell();
}

function closeResearchDrawer() {
  state.research.drawer = { ...state.research.drawer, open: false, loading: false };
  renderShell();
}

function renderNotificationMenu() {
  if (!state.notificationsOpen) return "";
  const items = state.notifications.length
    ? state.notifications.map((item) => `
        <button class="menu-list-item ${item.read ? "read" : ""}" data-action="notification-open" data-id="${item.id}" data-route="${item.route || ""}">
          <div class="menu-item-head">
            <strong>${escapeHtml(item.title || "Notification")}</strong>
            <small>${normalizeTime(item.createdAt)}</small>
          </div>
          <p>${escapeHtml(item.content || "")}</p>
          ${item.read ? "" : `<span class="menu-item-tag">Unread</span>`}
        </button>
      `).join("")
    : '<div class="empty compact-empty">No notifications</div>';
  return `
    <section class="floating-panel notification-panel">
      <div class="floating-panel-head">
        <strong>Notifications</strong>
        <button class="button mini-button" data-action="notifications-read-all">Mark all read</button>
      </div>
      <div class="menu-list">${items}</div>
    </section>
  `;
}

function renderProfileMenu() {
  if (!state.profileMenuOpen) return "";
  return `
    <section class="floating-panel profile-panel">
      <button class="menu-action" data-action="profile-settings">${icon("user")}<span>Profile Settings</span></button>
      <button class="menu-action" data-action="profile-security">${icon("grid")}<span>Security</span></button>
      <button class="menu-action" data-action="profile-preferences">${icon("sun")}<span>Preferences</span></button>
      <button class="menu-action danger" data-action="profile-signout">${icon("close")}<span>Sign Out</span></button>
    </section>
  `;
}

function renderPreferencesModal() {
  if (!state.preferencesOpen) return "";
  return `
    <div class="overlay" data-action="close-preferences">
      <section class="overlay-card" onclick="event.stopPropagation()">
        <div class="overlay-head">
          <h3>Preferences</h3>
          <button class="button button-icon" data-action="close-preferences">${icon("close")}</button>
        </div>
        <div class="overlay-body form-grid single-column">
          <label>Theme
            <select class="select" id="pref-theme">
              <option value="light" ${state.preferences.theme === "light" ? "selected" : ""}>Light</option>
              <option value="dark" ${state.preferences.theme === "dark" ? "selected" : ""}>Dark</option>
            </select>
          </label>
          <label>Notifications
            <select class="select" id="pref-notifications">
              <option value="true" ${state.preferences.notificationsEnabled ? "selected" : ""}>Enabled</option>
              <option value="false" ${state.preferences.notificationsEnabled ? "" : "selected"}>Muted</option>
            </select>
          </label>
          <label>Timezone
            <input class="input" value="${escapeHtml(state.preferences.timezone || "Asia/Shanghai")}" readonly />
          </label>
          <div class="toolbar">
            <button class="button button-primary" data-action="save-preferences">${icon("save")}Save</button>
          </div>
        </div>
      </section>
    </div>
  `;
}

function renderSecurityModal() {
  if (!state.securityOpen) return "";
  return `
    <div class="overlay" data-action="close-security">
      <section class="overlay-card" onclick="event.stopPropagation()">
        <div class="overlay-head">
          <h3>Security</h3>
          <button class="button button-icon" data-action="close-security">${icon("close")}</button>
        </div>
        <div class="overlay-body form-grid single-column">
          <label>Current Password<input class="input" id="security-current" type="password" autocomplete="current-password" /></label>
          <label>New Password<input class="input" id="security-next" type="password" autocomplete="new-password" /></label>
          <div class="toolbar">
            <button class="button button-primary" data-action="save-security">${icon("save")}Update Password</button>
          </div>
        </div>
      </section>
    </div>
  `;
}

function renderResearchDrawer() {
  if (!state.research.drawer.open) return "";
  const items = state.research.drawer.items.length
    ? state.research.drawer.items.map((item) => `
        <div class="drawer-item">
          <strong>${escapeHtml(item.title || "")}</strong>
          <small>${escapeHtml(item.subtitle || "")}${item.createdAt ? ` | ${normalizeTime(item.createdAt)}` : ""}</small>
          <p>${escapeHtml(item.meta || "")}</p>
        </div>
      `).join("")
    : '<div class="empty compact-empty">No data</div>';
  return `
    <aside class="detail-drawer open">
      <div class="drawer-head">
        <div>
          <h3>${escapeHtml(state.research.drawer.title || "Details")}</h3>
          <p>${state.research.drawer.total || 0} items</p>
        </div>
        <button class="button button-icon" data-action="drawer-close">${icon("close")}</button>
      </div>
      <div class="drawer-body">
        ${state.research.drawer.loading ? '<div class="drawer-loading">Loading...</div>' : ""}
        ${items}
      </div>
    </aside>
  `;
}

function renderShell() {
  const currentUser = state.currentUser || {};
  const avatarUrl = absoluteApiUrl(currentUser.avatarUrl || "");
  const avatarInitial = escapeHtml((currentUser.displayName || currentUser.username || "R").trim().slice(0, 1).toUpperCase() || "R");
  const historyBadge = state.research.cards.find((card) => card.key === "history")?.count;
  const nav = routes
    .map((route) => `
      <button class="nav-item ${state.route === route.id ? "active" : ""}" data-route="${route.id}">
        ${icon(route.icon)}
        <span class="nav-label">${route.label}</span>
        ${route.badge ? `<span class="badge ${route.id === "research" ? "red" : route.id === "planner" ? "green" : ""}">${route.id === "research" && historyBadge ? historyBadge : route.badge}</span>` : "<span></span>"}
      </button>
    `)
    .join("");

  app.innerHTML = `
    <div class="app-shell ${state.sidebarCollapsed ? "sidebar-collapsed" : ""}">
      <section class="workspace-top">
        <div class="product-lockup">
          <button class="hamburger" data-action="nav">${icon("menu")}</button>
          <div class="product-icon">${icon("book")}</div>
          <div>
            <div class="product-name">Research OS</div>
            <div class="product-subtitle">Academic Research Platform</div>
          </div>
        </div>
        <label class="global-search">
          ${icon("search")}
          <input id="global-query" placeholder="Search papers, files, tools, plans..." />
          <kbd>Ctrl K</kbd>
        </label>
        <div class="status-cluster">
          <span class="clock" id="clock">${formatBeijingTime(null, { hour: "2-digit", minute: "2-digit", second: "2-digit" })}</span>
          <div class="toggle-group">
            <button class="button button-icon ${state.theme === "light" ? "active-toggle" : ""}" data-action="theme-light" title="Light">${icon("sun")}</button>
            <button class="button button-icon ${state.theme === "dark" ? "active-toggle" : ""}" data-action="theme-dark" title="Dark">${icon("moon")}</button>
          </div>
          <div class="menu-anchor">
            <button class="button button-icon notification-button" data-action="notify" title="Notifications">
              ${icon("spark")}
              ${state.notificationUnreadCount ? `<span class="floating-badge">${state.notificationUnreadCount}</span>` : ""}
            </button>
            ${renderNotificationMenu()}
          </div>
          <div class="menu-anchor">
            <button class="user-block user-block-button" data-action="profile-menu">
              <span class="avatar ${avatarUrl ? "has-image" : ""}" ${avatarUrl ? `style="background-image:url('${avatarUrl.replace(/'/g, "%27")}')"` : ""}>${avatarUrl ? "" : avatarInitial}</span>
              <div>
                <div class="user-name">${escapeHtml(currentUser.displayName || "Research Admin")}</div>
                <div class="user-role">${escapeHtml(currentUser.role || "Administrator")}</div>
              </div>
            </button>
            ${renderProfileMenu()}
          </div>
        </div>
      </section>
      ${renderPreferencesModal()}
      ${renderSecurityModal()}
      <div class="workbench">
        <aside class="sidebar">
          <div class="nav-head">
            <div class="nav-title-row">
              <h2>Navigation</h2>
              <button class="button button-icon" data-action="nav-collapse" title="Collapse">${icon("chevron")}</button>
            </div>
            <p>Manage your research operations</p>
          </div>
          <nav class="nav-list" aria-label="Main Navigation">${nav}</nav>
          <section class="side-section">
            <h3>Quick Actions</h3>
            <div class="quick-list">
              <button class="quick-action" data-route="research" data-toast="Opened research">${icon("search")}<span>Paper Search</span></button>
              <button class="quick-action" data-route="knowledge" data-toast="Opened knowledge">${icon("database")}<span>Knowledge Summary</span></button>
              <button class="quick-action" data-route="ai-tools" data-toast="Opened AI tools">${icon("spark")}<span>Prompt Studio</span></button>
              <button class="quick-action" data-route="planner" data-toast="Opened planner">${icon("check")}<span>Research Check-in</span></button>
            </div>
          </section>
          <section class="status-card">
            <strong><i class="dot"></i>System Status</strong>
            <p>All systems operational<br />Last update: <span id="status-last-update">${formatBeijingTime()}</span></p>
          </section>
        </aside>
        <main class="main-view" id="main-view">${buildPage(state.route)}</main>
      </div>
      ${renderResearchDrawer()}
    </div>
  `;

  wireShell();
  wirePageHandlers();
  syncClockDisplay();
}

function researchPage() {
  const activeSession = state.research.sessions.find((item) => item.id === state.research.activeSessionId) || state.research.sessions[0] || null;
  const cards = state.research.cards.length ? state.research.cards : [
    { key: "papers", label: "Paper Results", count: state.researchPapers.length, preview: [] },
    { key: "mindmap", label: "Mind Map Nodes", count: state.research.mindMapNodes.length, preview: [] },
    { key: "summaries", label: "Quick Summaries", count: 0, preview: [] },
    { key: "knowledge", label: "Knowledge Items", count: 0, preview: [] },
    { key: "history", label: "Search History", count: state.history.research.length, preview: [] }
  ];
  const papers = state.researchPapers.length ? state.researchPapers : [];
  const cardIcons = { papers: "search", mindmap: "grid", summaries: "spark", knowledge: "database", history: "clock" };
  const cardColors = { papers: "var(--blue)", mindmap: "var(--green)", summaries: "var(--teal)", knowledge: "var(--violet)", history: "var(--red)" };

  return `
    <header class="page-header">
      <div>
        <h1>Research</h1>
        <p>${escapeHtml(activeSession?.title || "Research session")} | Beijing time synced | Session-based search and summary</p>
      </div>
      <div class="header-tools">
        <select class="select session-select" id="research-session-select">
          ${(state.research.sessions || []).map((session) => `<option value="${session.id}" ${session.id === state.research.activeSessionId ? "selected" : ""}>${escapeHtml(session.title)}</option>`).join("")}
        </select>
        <button class="button" data-action="research-last7">${icon("calendar")}${state.research.filters.dateRangeDays === 7 ? "Last 7 Days On" : "Last 7 Days"}</button>
        <button class="button" data-action="research-filter">${icon("filter")}${state.research.filters.keywordFilter ? `Filter: ${escapeHtml(state.research.filters.keywordFilter)}` : "Filters"}</button>
        <button class="button" data-action="research-refresh">${icon("refresh")}Refresh</button>
        <button class="button button-primary" data-action="research-new-session">${icon("plus")}New Search</button>
      </div>
    </header>
    <section class="metric-strip interactive-metrics">
      ${cards.map((card) => `
        <button class="metric-card metric-button" data-research-card="${card.key}" data-title="${escapeHtml(card.label)}">
          <div class="metric-top">
            <span class="metric-icon" style="--c:${cardColors[card.key] || "var(--blue)"}">${icon(cardIcons[card.key] || "grid")}</span>
            <span class="metric-delta">${card.count || 0}</span>
          </div>
          <div class="metric-value">${card.count || 0}</div>
          <div class="metric-label">${escapeHtml(card.label)}</div>
          <div class="metric-note">Click for details</div>
          <div class="progress"><span style="--w:${Math.max(18, Math.min(100, (card.count || 0) * 8))}%"></span></div>
        </button>
      `).join("")}
    </section>
    <section class="dashboard-grid">
      <article class="panel">
        <div class="panel-header">
          <div class="panel-title">${icon("book")}Paper Search And Session Map</div>
          <div class="toolbar">
            <span class="segment active">${escapeHtml(activeSession?.title || "Active Session")}</span>
          </div>
        </div>
        <div class="panel-body">
          <div class="search-row">
            <input class="input" id="research-query" placeholder="Enter keywords, for example single-cell immunity" />
            <button class="button button-primary" id="research-search-btn">${icon("search")}Search</button>
            <button class="button" id="research-summary-btn">${icon("spark")}Quick Summary</button>
          </div>
          <div class="split-work">
            <div>
              <div class="table-wrap">
                <table class="table">
                  <thead><tr><th>Title</th><th>Source</th><th>Status</th><th>Actions</th></tr></thead>
                  <tbody>
                    ${(papers.length ? papers : [{ id: 0, title: "No papers yet", source: "Run a search", status: "Idle" }]).map((paper) => `
                      <tr>
                        <td>${escapeHtml(paper.title)}</td>
                        <td>${escapeHtml(paper.source || paper.journal || "Academic")}</td>
                        <td>${escapeHtml(paper.status || "PENDING")}</td>
                        <td class="table-actions">
                          ${paper.id ? `<button class="button mini-button" data-act="summarize" data-id="${paper.id}">${icon("spark")}Summarize</button>` : ""}
                          ${paper.id ? `<button class="button mini-button" data-act="add-kb" data-id="${paper.id}">${icon("database")}Add To KB</button>` : ""}
                        </td>
                      </tr>
                    `).join("")}
                  </tbody>
                </table>
              </div>
              <div class="mind-map dynamic-mind-map" style="margin-top:18px">${renderMindMapNodes()}</div>
            </div>
            <aside class="side-panel">
              <div class="side-block">
                <h3>Search History</h3>
                <div class="list" id="research-history">${renderResearchHistory()}</div>
              </div>
              <div class="side-block">
                <h3>Current Filters</h3>
                <div class="list">
                  <div class="list-row"><strong>Date Range</strong><small>${state.research.filters.dateRangeDays ? `${state.research.filters.dateRangeDays} days` : "All time"}</small></div>
                  <div class="list-row"><strong>Keyword</strong><small>${escapeHtml(state.research.filters.keywordFilter || "None")}</small></div>
                </div>
              </div>
            </aside>
          </div>
        </div>
      </article>
      ${contextPanel("Research Queue", [
        ["Active Session", activeSession?.title || "None"],
        ["Recent Searches", String(state.history.research.length)],
        ["Mind Map Nodes", String(state.research.mindMapNodes.length)]
      ])}
    </section>
  `;
}

function renderMindMapNodes() {
  const nodes = state.research.mindMapNodes || [];
  if (!nodes.length) {
    return '<div class="map-legend"><h4>Mind map</h4><p class="muted">Search papers to generate the current session map.</p></div>';
  }
  const root = nodes[0];
  const children = nodes.slice(1, 6);
  const positions = [
    { pin: "left:18%;top:20%", node: "left:8%;top:40%" },
    { pin: "left:44%;top:12%", node: "left:34%;top:32%" },
    { pin: "left:72%;top:24%", node: "left:62%;top:44%" },
    { pin: "left:24%;top:60%", node: "left:14%;top:78%" },
    { pin: "left:62%;top:62%", node: "left:52%;top:80%" }
  ];
  return `
    <span class="map-pin" style="left:44%;top:42%">${icon("book")}</span>
    <span class="map-node" style="left:36%;top:58%">${escapeHtml(root.label || "Session")}</span>
    ${children.map((node, index) => `
      <span class="map-pin" style="${positions[index]?.pin || "left:20%;top:20%"}">${icon(index % 2 === 0 ? "database" : "spark")}</span>
      <span class="map-node" style="${positions[index]?.node || "left:10%;top:40%"}">${escapeHtml(node.label)}</span>
    `).join("")}
    <div class="map-legend">
      <h4>Mind map</h4>
      <p class="muted">Current session nodes are persisted by session id and updated after each search.</p>
    </div>
  `;
}

function renderResearchHistory() {
  const history = Array.isArray(state.history?.research) ? state.history.research : [];
  if (!history.length) return '<div class="empty">No research history</div>';
  return history
    .map((item) => `<div class="list-row"><strong>${escapeHtml(item.text)}</strong><small>${item.time || ""}</small></div>`)
    .join("");
}

function wireShell() {
  document.querySelectorAll("[data-route]").forEach((button) => {
    button.addEventListener("click", () => {
      const target = button.dataset.route;
      if (button.dataset.toast) toast(button.dataset.toast);
      state.profileMenuOpen = false;
      state.notificationsOpen = false;
      setRoute(target);
    });
  });

  const globalQuery = document.getElementById("global-query");
  globalQuery?.addEventListener("keydown", (event) => {
    if (event.key === "Enter") {
      const query = globalQuery.value.trim();
      if (!query) return toast("Please enter a search query");
      toast(`Searched: ${query}`);
    }
  });

  document.querySelector("[data-action='nav']")?.addEventListener("click", () => {
    state.sidebarCollapsed = !state.sidebarCollapsed;
    applySidebarPreference();
    renderShell();
  });
  document.querySelector("[data-action='nav-collapse']")?.addEventListener("click", () => {
    state.sidebarCollapsed = !state.sidebarCollapsed;
    applySidebarPreference();
    renderShell();
  });
  document.querySelector("[data-action='theme-light']")?.addEventListener("click", () => {
    setTheme("light", true);
    state.preferences.theme = "light";
    renderShell();
  });
  document.querySelector("[data-action='theme-dark']")?.addEventListener("click", () => {
    setTheme("dark", true);
    state.preferences.theme = "dark";
    renderShell();
  });
  document.querySelector("[data-action='notify']")?.addEventListener("click", async () => {
    state.notificationsOpen = !state.notificationsOpen;
    state.profileMenuOpen = false;
    if (state.notificationsOpen) {
      try {
        await refreshNotifications();
      } catch (error) {
        toast(error.message);
      }
    }
    renderShell();
  });
  document.querySelector("[data-action='profile-menu']")?.addEventListener("click", () => {
    state.profileMenuOpen = !state.profileMenuOpen;
    state.notificationsOpen = false;
    renderShell();
  });
  document.querySelector("[data-action='profile-settings']")?.addEventListener("click", () => {
    state.profileMenuOpen = false;
    setRoute("profile");
  });
  document.querySelector("[data-action='profile-security']")?.addEventListener("click", () => {
    state.profileMenuOpen = false;
    state.securityOpen = true;
    renderShell();
  });
  document.querySelector("[data-action='profile-preferences']")?.addEventListener("click", () => {
    state.profileMenuOpen = false;
    state.preferencesOpen = true;
    renderShell();
  });
  document.querySelector("[data-action='profile-signout']")?.addEventListener("click", logout);
  document.querySelectorAll("[data-action='close-preferences']").forEach((button) => button.addEventListener("click", () => {
    state.preferencesOpen = false;
    renderShell();
  }));
  document.querySelectorAll("[data-action='close-security']").forEach((button) => button.addEventListener("click", () => {
    state.securityOpen = false;
    renderShell();
  }));
  document.querySelector("[data-action='save-preferences']")?.addEventListener("click", async () => {
    try {
      const theme = document.getElementById("pref-theme")?.value || "light";
      const notificationsEnabled = document.getElementById("pref-notifications")?.value !== "false";
      const data = await apiRequest("/me/preferences", {
        method: "PUT",
        body: JSON.stringify({ theme, notificationsEnabled })
      });
      state.preferences = data;
      setTheme(data.theme || theme);
      state.preferencesOpen = false;
      toast("Preferences saved");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelector("[data-action='save-security']")?.addEventListener("click", async () => {
    try {
      const currentPassword = document.getElementById("security-current")?.value.trim();
      const newPassword = document.getElementById("security-next")?.value.trim();
      if (!currentPassword || !newPassword) return toast("Please enter both passwords");
      await apiRequest("/me/password", {
        method: "POST",
        body: JSON.stringify({ currentPassword, newPassword })
      });
      state.securityOpen = false;
      toast("Password updated");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelector("[data-action='notifications-read-all']")?.addEventListener("click", async () => {
    try {
      await apiRequest("/notifications/read-all", { method: "POST" });
      await refreshNotifications();
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelectorAll("[data-action='notification-open']").forEach((button) => button.addEventListener("click", async () => {
    try {
      await apiRequest(`/notifications/${button.dataset.id}/read`, { method: "POST" });
      await refreshNotifications();
      state.notificationsOpen = false;
      if (button.dataset.route) setRoute(button.dataset.route);
      else renderShell();
    } catch (error) {
      toast(error.message);
    }
  }));
  document.querySelector("[data-action='drawer-close']")?.addEventListener("click", closeResearchDrawer);
}

function wireResearch() {
  const runSearch = async () => {
    const input = document.getElementById("research-query");
    const query = input?.value.trim();
    if (!query) return toast("请输入关键词");
    try {
      await apiRequest("/research/search", {
        method: "POST",
        body: JSON.stringify({ queryText: query, sessionId: state.research.activeSessionId })
      });
      await refreshResearchDashboard();
      toast("论文搜索完成");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  };

  document.getElementById("research-search-btn")?.addEventListener("click", runSearch);
  document.getElementById("research-summary-btn")?.addEventListener("click", () => toast("请选择表格中的论文进行总结"));
  document.getElementById("research-session-select")?.addEventListener("change", async (event) => {
    try {
      await apiRequest(`/research/sessions/${event.target.value}/activate`, { method: "POST" });
      await refreshResearchDashboard();
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelector("[data-action='research-refresh']")?.addEventListener("click", async () => {
    try {
      await refreshResearchDashboard();
      renderShell();
      toast("Research dashboard refreshed");
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelector("[data-action='research-last7']")?.addEventListener("click", async () => {
    try {
      const nextValue = state.research.filters.dateRangeDays === 7 ? null : 7;
      await apiRequest(`/research/sessions/${state.research.activeSessionId}`, {
        method: "PUT",
        body: JSON.stringify({ dateRangeDays: nextValue, keywordFilter: state.research.filters.keywordFilter, activate: true })
      });
      await refreshResearchDashboard();
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelector("[data-action='research-filter']")?.addEventListener("click", async () => {
    const nextKeyword = window.prompt("输入过滤关键词，留空则清除过滤器", state.research.filters.keywordFilter || "");
    if (nextKeyword === null) return;
    try {
      await apiRequest(`/research/sessions/${state.research.activeSessionId}`, {
        method: "PUT",
        body: JSON.stringify({ keywordFilter: nextKeyword.trim(), dateRangeDays: state.research.filters.dateRangeDays, activate: true })
      });
      await refreshResearchDashboard();
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelector("[data-action='research-new-session']")?.addEventListener("click", async () => {
    try {
      const query = document.getElementById("research-query")?.value.trim() || "";
      const session = await apiRequest("/research/sessions", {
        method: "POST",
        body: JSON.stringify({ title: query || "New Research Session", activate: true })
      });
      state.research.activeSessionId = session.id;
      if (query) {
        await apiRequest("/research/search", {
          method: "POST",
          body: JSON.stringify({ queryText: query, sessionId: session.id })
        });
      }
      await refreshResearchDashboard();
      toast("New research session created");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.querySelectorAll("[data-act='summarize']").forEach((button) => button.addEventListener("click", async () => {
    try {
      const data = await apiRequest(`/research/papers/${button.dataset.id}/summarize`, { method: "POST" });
      await refreshResearchDashboard();
      toast("Summary generated");
      state.research.detailCache.summaries = null;
      await openResearchDrawer("summaries", "快速总结");
      console.info("Paper summary", data.summaryMd);
    } catch (error) {
      toast(error.message);
    }
  }));
  document.querySelectorAll("[data-act='add-kb']").forEach((button) => button.addEventListener("click", async () => {
    try {
      await apiRequest(`/research/papers/${button.dataset.id}/add-to-knowledge`, { method: "POST" });
      await refreshKnowledge();
      await refreshResearchDashboard();
      toast("Added to knowledge base");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  }));
  document.querySelectorAll("[data-research-card]").forEach((button) => button.addEventListener("click", () => {
    openResearchDrawer(button.dataset.researchCard, button.dataset.title);
  }));
}

function wireProfile() {
  const save = async () => {
    const name = document.getElementById("profile-name")?.value.trim();
    if (!name) return toast("Display name is required");
    const bio = document.getElementById("profile-bio")?.value.trim() || "";
    try {
      const data = await apiRequest("/me/profile", {
        method: "PUT",
        body: JSON.stringify({ displayName: name, bio })
      });
      state.currentUser = data.profile;
      toast("Profile saved");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  };

  const uploadAvatar = async (file) => {
    if (!file) return;
    if (file.size > 1024 * 1024) return toast("Avatar must be <= 1MB");
    if (!/^image\/(jpeg|png|webp|gif)$/.test(file.type)) return toast("Avatar supports JPG, PNG, WEBP, GIF only");
    const form = new FormData();
    form.append("file", file);
    try {
      const data = await apiRequest("/me/avatar", { method: "POST", body: form });
      state.currentUser = { ...(state.currentUser || {}), avatarUrl: data.avatarUrl };
      const input = document.getElementById("profile-avatar-name");
      if (input) input.value = file.name;
      toast("Avatar uploaded");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  };

  document.getElementById("save-profile")?.addEventListener("click", save);
  document.getElementById("save-profile-inline")?.addEventListener("click", save);
  const fileInput = document.getElementById("profile-avatar-file");
  document.getElementById("upload-avatar")?.addEventListener("click", () => fileInput?.click());
  fileInput?.addEventListener("change", () => uploadAvatar(fileInput.files?.[0]));
  document.getElementById("connect-wechat")?.addEventListener("click", async () => {
    try {
      await apiRequest("/me/oauth/wechat", { method: "POST", body: JSON.stringify({}) });
      await refreshNotifications();
      toast("WeChat linked");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.getElementById("connect-feishu")?.addEventListener("click", async () => {
    try {
      await apiRequest("/me/oauth/feishu", { method: "POST", body: JSON.stringify({}) });
      await refreshNotifications();
      toast("Feishu linked");
      renderShell();
    } catch (error) {
      toast(error.message);
    }
  });
  document.getElementById("logout-profile")?.addEventListener("click", logout);
}

routes.splice(0, routes.length,
  { id: "research", label: "Research", icon: "book", badge: "5" },
  { id: "knowledge", label: "Knowledge", icon: "database", badge: "25" },
  { id: "web-search", label: "Web Search", icon: "search", badge: "MD" },
  { id: "ai-tools", label: "AI Tools", icon: "spark", badge: "3" },
  { id: "planner", label: "Planner", icon: "calendar", badge: "Today" },
  { id: "relax", label: "Relax", icon: "coffee", badge: "" },
  { id: "profile", label: "Profile", icon: "user", badge: "" }
);

Object.assign(pageCopy, {
  research: ["Research", "Session-based paper search, mind map updates, quick summary, knowledge import, and history"],
  knowledge: ["Knowledge", "Manage folders and files, then search, summarize, and ask over your knowledge base"],
  "web-search": ["Web Search", "Run multi-source web search and save Markdown results"],
  "ai-tools": ["AI Tools", "Prompt optimization and biomedical assistant workflows"],
  planner: ["Planner", "Pomodoro timer, tasks, calendar, and check-ins"],
  relax: ["Relax", "Lightweight utilities and daily recommendations"],
  profile: ["Profile", "Edit profile, upload avatar, manage account bindings, and sign out"]
});

init();
