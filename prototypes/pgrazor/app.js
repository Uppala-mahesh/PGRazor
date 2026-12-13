"use strict";
const designs = {
  a: { name: "Field guide", layout: "Rail", theme: "light" },
  b: { name: "Night watch", layout: "Grid", theme: "dark" },
  c: { name: "Trail journal", layout: "Dock", theme: "light" },
};
function artUrl(name) {
  return `art/${name}.png`;
}
function art(name) {
  return `<img class="game-art art-${name}" src="${artUrl(name)}" alt="" draggable="false">`;
}
const features = [
  {
    id: "location",
    name: "Location & Map",
    sub: "Walking speed, saved places",
    group: "Play",
    keywords: "teleport autowalk speed",
  },
  {
    id: "hunting",
    name: "Hunting",
    sub: "Species, size & encounter filters",
    group: "Play",
    keywords: "catching shiny iv costume background event rare",
  },
  {
    id: "routes",
    name: "In-game Routes",
    sub: "Normal, Daily Cells and Loop",
    group: "Play",
    keywords: "zygarde normal loop",
  },
  {
    id: "rallies",
    name: "Stamp Rallies",
    sub: "Japan, Sendai & Mexico City",
    group: "Play",
    keywords: "japan lapras hawlucha gpx",
  },
  {
    id: "defenders",
    name: "Gym Defenders",
    sub: "Placement timers & estimated coins",
    group: "Automation",
    keywords: "gym feed coins",
  },
  {
    id: "vgp",
    name: "Go Plus, Stops & Items",
    sub: "Catch, spin and manage items",
    group: "Automation",
    keywords: "vgp pokestop auto",
  },
  {
    id: "party",
    name: "Party Play",
    sub: "Nearby parties and invite codes",
    group: "Community",
    keywords: "friends share join",
  },
  {
    id: "display",
    name: "Display & Shortcuts",
    sub: "Theme, text size and menu order",
    group: "App",
    keywords: "theme font quick menu reorder",
  },
  {
    id: "accounts",
    name: "Accounts & Backup",
    sub: "Profiles and demo preferences",
    group: "App",
    keywords: "settings export",
  },
];
const defaults = {
  design: "a",
  device: "phone",
  theme: "light",
  large: false,
  speed: 9.3,
  vgp: false,
  spin: true,
  catch: true,
  feed: false,
  deploy: false,
  species: "Combee",
  size: "Any",
  costume: "Any",
  background: false,
  shiny: false,
  routeMode: "Normal",
  loopCount: 5,
  shortcuts: [
    "location",
    "hunting",
    "routes",
    "rallies",
    "defenders",
    "party",
    "display",
  ],
  rally: 0,
};
let saved = {};
try {
  saved = JSON.parse(localStorage.getItem("pgrazor-ui-demo") || "{}");
} catch (_) {
  /* A fresh demo remains available when storage is blocked. */
}
const state = { ...defaults, ...saved };
if (!designs[state.design]) state.design = "a";
state.shortcuts = Array.isArray(state.shortcuts)
  ? [
      ...new Set(
        state.shortcuts.filter((id) => features.some((f) => f.id === id)),
      ),
    ]
  : [...defaults.shortcuts];
let page = "home",
  tab = "All",
  query = "",
  toastTimer;
const jobs = {};
let defenders = [
  { name: "Dragonite", gym: "Lakefront Pavilion", age: 28640 },
  { name: "Snorlax", gym: "Marsh Boardwalk", age: 9530 },
];
const device = document.querySelector("#device");
const content = document.querySelector("#panel-content");
const panel = document.querySelector("#panel");
const quick = document.querySelector("#quick-menu");
const escapeHtml = (value) =>
  String(value).replace(
    /[&<>"']/g,
    (c) =>
      ({ "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;" })[
        c
      ],
  );
function save() {
  try {
    localStorage.setItem("pgrazor-ui-demo", JSON.stringify(state));
  } catch (_) {
    toast("Storage unavailable. Changes last for this session.");
  }
}
function toast(message) {
  const el = document.querySelector("#toast");
  el.textContent = message;
  el.classList.add("visible");
  clearTimeout(toastTimer);
  toastTimer = setTimeout(() => el.classList.remove("visible"), 3200);
}
function feature(id) {
  return features.find((f) => f.id === id);
}
function action(label, cmd, style = "primary", attrs = "") {
  return `<button class="${style}" data-action="${cmd}" ${attrs}>${label}</button>`;
}
function toggle(label, key) {
  return `<div class="row"><label id="label-${key}">${label}</label><button class="toggle" role="switch" aria-labelledby="label-${key}" aria-checked="${!!state[key]}" data-toggle="${key}"></button></div>`;
}
function select(label, key, values) {
  return `<label class="field">${label}<select data-setting="${key}">${values.map((v) => `<option ${state[key] === v ? "selected" : ""}>${v}</option>`).join("")}</select></label>`;
}
function field(label, key, value, type = "text") {
  return `<label class="field">${label}<input type="${type}" data-setting="${key}" value="${escapeHtml(value)}"></label>`;
}
function renderShell() {
  device.dataset.design = state.design;
  device.dataset.theme = state.theme;
  device.className = `device ${state.device} ${state.large ? "large-text" : ""}`;
  document.querySelector("#design-options").innerHTML = Object.entries(designs)
    .map(
      ([id, d]) =>
        `<button class="design-option" data-design="${id}" aria-pressed="${state.design === id}">${d.name}<small>${d.layout}</small></button>`,
    )
    .join("");
  document.querySelector("#theme-button").textContent =
    `◐ Switch to ${state.theme === "dark" ? "light" : "dark"}`;
  document
    .querySelector("#text-button")
    .setAttribute("aria-pressed", state.large);
  document
    .querySelectorAll("[data-device]")
    .forEach((b) =>
      b.setAttribute("aria-pressed", b.dataset.device === state.device),
    );
  quick.innerHTML =
    state.shortcuts
      .map(
        (id) =>
          `<button data-open="${id}" aria-label="${feature(id).name}" title="${feature(id).name}">${art(id)}</button>`,
      )
      .join("") +
    `<button data-open="home" aria-label="Main panel" title="Main panel">${art("home")}</button>`;
  document.querySelector("#vgp-button").setAttribute("aria-pressed", state.vgp);
  document.querySelector("#vgp-button span").textContent = state.vgp
    ? "VGP on"
    : "VGP off";
  document.querySelector("#bottom-tabs").innerHTML = [
    "All",
    "Play",
    "Automation",
    "Community",
    "App",
  ]
    .map(
      (t, i) =>
        `<button data-tab="${t}" role="tab" aria-selected="${tab === t}"><span>${art(["home", "hunting", "routes", "party", "display"][i])}</span>${t}</button>`,
    )
    .join("");
  drawMap();
}
function openPage(id) {
  page = id;
  query = "";
  panel.hidden = false;
  quick.hidden = !wideMap.matches;
  drawMap();
  renderPage();
  content.scrollTop = 0;
  document.querySelector("#close-panel").focus({ preventScroll: true });
}
function renderHome() {
  content.innerHTML = `<div class="search"><span aria-hidden="true">⌕</span><input id="search" type="search" placeholder="Find a feature or setting" aria-label="Search features" value="${escapeHtml(query)}"></div><div id="home-results"></div>`;
  renderResults();
}
function renderResults() {
  const results = document.querySelector("#home-results");
  const matched = features.filter(
    (f) =>
      (tab === "All" || f.group === tab) &&
      (f.name + " " + f.sub + " " + f.keywords)
        .toLowerCase()
        .includes(query.toLowerCase()),
  );
  let html = query
    ? ""
    : `<button class="hunt-banner" data-open="hunting"><span><small>Hunting target</small><strong>${escapeHtml(state.species)}</strong><span>Encounter filters ›</span></span>${art({ Audino: "audino", Trubbish: "trubbish", Pikachu: "pikachu", Combee: "hunting" }[state.species] || "home")}</button><div class="telemetry"><span>Walking <b>${Number(state.speed).toFixed(1)} km/h</b></span><span>Cooldown <b>Ready</b></span></div>`;
  if (state.design === "b" && !query) {
    html += `<div class="section-label">PINNED ACTIONS</div><div class="pinned"><button data-open="hunting">Start a hunt</button><button data-open="routes">Walk a route</button></div>`;
    const running = Object.entries(jobs).filter(
      ([, j]) => j.status === "Running",
    );
    if (running.length)
      html += `<div class="detail-card"><span class="tag">ACTIVE</span><p>${running.map(([id]) => escapeHtml(feature(id)?.name || "Rally")).join(" · ")}</p></div>`;
  }
  for (const group of ["Play", "Automation", "Community", "App"]) {
    const rows = matched.filter((f) => f.group === group);
    if (!rows.length) continue;
    html += `<div class="section-label">${group}</div><div class="feature-group">${rows.map((f) => `<button class="feature" data-open="${f.id}"><span class="feature-icon" aria-hidden="true">${art(f.id)}</span><span><strong>${f.name}</strong><small>${f.sub}</small></span><span class="arrow" aria-hidden="true">›</span></button>`).join("")}</div>`;
  }
  results.innerHTML =
    html +
    (matched.length
      ? ""
      : '<p class="empty">No matching features. Try “speed”, “cells” or “theme”.</p>');
}
function renderPage() {
  document.querySelector("#panel-title").innerHTML =
    page === "home"
      ? "Field menu"
      : escapeHtml(feature(page)?.name || "Rally preview");
  document.querySelector("#panel-kicker").textContent =
    page === "home" ? "PGRazor" : "Field menu";
  document.querySelector("#back-button").hidden = page === "home";
  if (page === "home") {
    renderHome();
    return;
  }
  const views = {
    location: locationView,
    hunting: huntingView,
    routes: routesView,
    rallies: ralliesView,
    rally: rallyView,
    defenders: defenderView,
    vgp: vgpView,
    party: partyView,
    display: displayView,
    accounts: accountsView,
  };
  content.innerHTML = views[page]();
  const canvas = content.querySelector(".route-map");
  if (canvas) drawRoute(canvas, RALLIES[state.rally].points);
  updateProgress();
}
function locationView() {
  return `<p class="subtitle">Plan your next move around Lake St. Clair.</p><div class="detail-card"><span class="tag">CURRENT DEMO LOCATION</span><h3 style="margin-top:14px">Lakefront Pavilion</h3><p class="hint">42.575° N · 82.799° W</p>${field("Destination coordinates", "coordinates", state.coordinates || "42.578, -82.795")}<div class="actions">${action("Preview walk", "walk")}${action("Preview teleport", "teleport", "secondary")}</div></div><label class="field">Walking speed <output id="speed-output">${state.speed} km/h</output><input type="range" min="1" max="30" step="0.1" value="${state.speed}" data-setting="speed" aria-label="Walking speed"></label><p class="hint">Movement previews update the demo map.</p>`;
}
function huntingView() {
  return `<p class="subtitle">Choose which encounters to check.</p><div class="detail-card">${select("Species", "species", ["Combee", "Audino", "Trubbish", "Pikachu", "Any species"])}${select("Size", "size", ["Any", "XXS", "XXL"])}${select("Costume", "costume", ["Any", "Costumed", "Uncostumed"])}${toggle("Location background", "background")}${toggle("Shiny only", "shiny")}</div><p class="hint">Background, size and costume matches use sample encounters.</p>${jobView("hunting", "Start hunt")}`;
}
function routesView() {
  return `<p class="subtitle">Choose a route mode.</p><div class="chips" aria-label="Route mode">${["Normal", "Daily Cells", "Loop"].map((m) => `<button data-mode="${m}" aria-pressed="${state.routeMode === m}">${m}</button>`).join("")}</div><div class="detail-card"><span class="tag">LAKE ST. CLAIR</span><h3 style="margin-top:14px">The lakeside loop</h3><p class="hint">Demo in-game Route · 0.8 km · about 5 minutes</p><p class="hint">${state.routeMode === "Daily Cells" ? "Moves between demo routes until three simulated cells are collected." : state.routeMode === "Loop" ? "Repeats confirmed demo runs up to your selected limit." : "Completes one demo Route and stops."}</p>${state.routeMode === "Loop" ? `<label class="field">Number of loops<input type="number" data-setting="loopCount" min="1" max="20" value="${state.loopCount}"></label>` : ""}</div>${jobView("routes", "Start route")}`;
}
function ralliesView() {
  return `<p class="subtitle">Imported GPX collections. Event availability and rewards are unverified.</p>${RALLIES.map((r, i) => `<button class="feature detail-card" data-rally="${i}"><span class="feature-icon">${art(r.kind === "walk" ? "routes" : "rallies")}</span><span><strong>${escapeHtml(r.name)}</strong><small>${r.points.length} ${r.kind === "walk" ? "path points" : "stops"} · ${escapeHtml(r.region)}</small></span><span class="arrow">›</span></button>`).join("")}`;
}
function rallyView() {
  const r = RALLIES[state.rally];
  return `<p class="subtitle">${escapeHtml(r.region)} · supplied GPX</p><h3>${escapeHtml(r.name)}</h3><canvas class="route-map" aria-label="GPX coordinate preview"></canvas><p class="hint">${r.points.length} ${r.kind === "walk" ? "path points in original order" : "unique stops"} · ${r.kind === "walk" ? "Saved walking path" : "Waypoint collection"}</p>${r.note ? `<p class="hint">${escapeHtml(r.note)}</p>` : ""}${jobView("rally", r.kind === "walk" ? "Preview walk" : "Start demo tour")}`;
}
function defenderView() {
  return `<p class="subtitle">Sample placements, refreshed in this demo.</p>${defenders.map((d, i) => `<div class="detail-card"><span class="defender-art" aria-hidden="true">${art(d.name === "Snorlax" ? "snorlax" : "defenders")}</span><h3>${d.name}</h3><p class="hint">${d.gym}</p><div class="metric" data-age="${i}">${formatAge(d.age)}</div><span class="tag">Estimated coins · ${Math.min(50, Math.floor(d.age / 600))}</span>${action("Share battle request", `share-${i}`, "secondary")}</div>`).join("") || '<p class="empty">Both demo defenders have returned.</p>'}<p class="hint">Combined estimated return is capped at 50 coins before coins already earned today.</p><div class="detail-card">${toggle("Feed my defenders", "feed")}${toggle("Place an eligible defender", "deploy")}</div>${action("Simulate defender returning", "return", "secondary", defenders.length ? "" : "disabled")}`;
}
function vgpView() {
  return `<p class="subtitle">Choose what Go Plus handles while you explore.</p><div class="detail-card">${toggle("Virtual Go Plus", "vgp")}${toggle("Catch Pokémon", "catch")}${toggle("Spin PokéStops", "spin")}</div><p class="hint">These controls update the GO button on the demo map.</p>`;
}
function partyView() {
  return `<p class="subtitle">Sample parties near the demo location.</p><label class="field">Search radius<select id="party-radius"><option value="5">Within 5 km</option><option value="1">Within 1 km</option></select></label><div id="party-list">${partyCards(5)}</div><div class="detail-card"><h3>Join with a code</h3><label class="field">Party code<input id="party-code" inputmode="numeric" maxlength="9" placeholder="Enter 9 digits"></label>${action("Preview join", "join")}</div><p class="hint">Party invites and joining are simulated locally.</p>`;
}
function partyCards(radius) {
  return [
    {
      name: "Lakeside explorers",
      distance: 0.4,
      code: "482731095",
      count: "2 / 4",
    },
    { name: "Stardust walk", distance: 2.1, code: "713094826", count: "3 / 4" },
  ]
    .filter((p) => p.distance <= radius)
    .map(
      (p) =>
        `<div class="detail-card"><span class="tag">${p.count} PLAYERS</span><h3 style="margin-top:12px">${p.name}</h3><p class="hint">${p.distance} km away · sample party</p>${action("Use invite code", `invite-${p.code}`, "secondary")}</div>`,
    )
    .join("");
}
function displayView() {
  return `<p class="subtitle">Keep the controls you use close at hand.</p><div class="detail-card">${toggle("Light appearance", "light")}${toggle("Larger text", "large")}</div><div class="section-label">QUICK MENU ORDER</div><p class="hint">Move shortcuts up or down. Hold a menu icon to see its name.</p>${state.shortcuts.map((id, i) => `<div class="shortcut-row"><span>${art(id)}</span><strong>${feature(id).name}</strong><button data-move="${i},-1" aria-label="Move ${feature(id).name} up" ${i === 0 ? "disabled" : ""}>↑</button><button data-move="${i},1" aria-label="Move ${feature(id).name} down" ${i === state.shortcuts.length - 1 ? "disabled" : ""}>↓</button></div>`).join("")}`;
}
function accountsView() {
  return `<div class="detail-card"><span class="tag">DEMO PROFILE</span><h3 style="margin-top:14px">Lakefront Trainer</h3><p class="hint">Settings are stored locally in this browser.</p></div>${action("Export demo settings", "export", "secondary")}${action("Reset all demo settings", "reset", "secondary")}`;
}
function jobView(id, label) {
  const job = jobs[id];
  return `<div class="detail-card" data-job="${id}"><span class="status-text">${job?.status || "Ready"}</span><div class="progress-bar"><span style="width:${job?.progress || 0}%"></span></div><p class="hint job-detail">${job?.detail || "Simulated session · ready when you are"}</p><div class="actions">${action(label, `start-${id}`)}${action("Pause", `pause-${id}`, "secondary")}${action("Stop", `stop-${id}`, "secondary")}</div>${action("Simulate connection error", `error-${id}`, "secondary")}</div>`;
}
function startJob(id) {
  const target =
    id === "routes"
      ? state.routeMode === "Daily Cells"
        ? 3
        : state.routeMode === "Loop"
          ? Number(state.loopCount)
          : 1
      : id === "rally"
        ? RALLIES[state.rally].points.length
        : 10;
  jobs[id] = {
    status: "Running",
    progress: 0,
    done: 0,
    target,
    detail: "Starting demo session…",
    mode: state.routeMode,
  };
  renderPage();
  toast("Demo session started");
}
function updateProgress() {
  for (const [id, j] of Object.entries(jobs)) {
    const card = content.querySelector(`[data-job="${id}"]`);
    if (!card) continue;
    card.querySelector(".status-text").textContent = j.status;
    card
      .querySelector(".status-text")
      .classList.toggle("error", j.status === "Error");
    card.querySelector(".progress-bar span").style.width = j.progress + "%";
    card.querySelector(".job-detail").textContent = j.detail;
    const pause = card.querySelector(`[data-action="pause-${id}"]`);
    pause.textContent = j.status === "Paused" ? "Resume" : "Pause";
    pause.disabled = !["Running", "Paused"].includes(j.status);
    card.querySelector(`[data-action="start-${id}"]`).disabled = [
      "Running",
      "Paused",
    ].includes(j.status);
    card.querySelector(`[data-action="stop-${id}"]`).disabled = ![
      "Running",
      "Paused",
    ].includes(j.status);
  }
}
function formatAge(n) {
  return `${Math.floor(n / 3600)}h ${String(Math.floor(n / 60) % 60).padStart(2, "0")}m ${String(n % 60).padStart(2, "0")}s`;
}
// A locally drawn park map. Only the orange walking track comes from the supplied GPX.
function drawMap() {
  const canvas = document.querySelector("#map");
  const w = device.clientWidth,
    h = device.clientHeight;
  if (!w || !h) return;
  const ratio = Math.min(window.devicePixelRatio || 1, 2);
  canvas.width = Math.round(w * ratio);
  canvas.height = Math.round(h * ratio);
  const ctx = canvas.getContext("2d");
  ctx.scale(ratio, ratio);
  const sceneWidth =
    panel.hidden || !wideMap.matches ? w : w - panel.offsetWidth - 18;
  const scale = Math.max(sceneWidth / 830, h / 690);
  ctx.translate(sceneWidth / 2, h / 2);
  ctx.scale(scale, scale);
  ctx.translate(-415, -345);
  ctx.fillStyle = "#acd4d7";
  ctx.fillRect(-1500, -900, 4000, 3000);
  const shore =
    "M-800 -600H1150 Q855 -40 743 99 Q688 132 654 190 Q641 222 595 260 Q545 291 524 352 Q500 409 437 438 Q359 482 315 549 Q275 620 188 663 Q99 710 29 834 L-800 1200Z";
  function line(path, color, width) {
    ctx.strokeStyle = color;
    ctx.lineWidth = width;
    ctx.stroke(new Path2D(path));
  }
  for (const [width, color] of [
    [156, "#afd8dc"],
    [102, "#b8dee0"],
    [52, "#c6e3de"],
    [18, "#e1e9cb"],
  ])
    line(shore, color, width);
  const land = new Path2D(shore);
  ctx.fillStyle = "#dfdfbd";
  ctx.fill(land);
  ctx.save();
  ctx.clip(land);
  let seed = 99;
  function random() {
    seed = (1664525 * seed + 1013904223) >>> 0;
    return seed / 4294967296;
  }
  for (let i = 0; i < 380; i++) {
    const x = random() * 1100 - 140,
      y = random() * 1080 - 200,
      r = 7 + random() * 23;
    ctx.fillStyle = i % 3 ? "#c7d1a5" : "#becda1";
    ctx.beginPath();
    ctx.ellipse(x, y, r, r * 0.76, -0.38, 0, Math.PI * 2);
    ctx.fill();
  }
  for (let i = 0; i < 1700; i++) {
    const x = random() * 1050 - 100,
      y = random() * 940 - 100;
    ctx.fillStyle = i % 2 ? "#748f701f" : "#fffee54d";
    ctx.fillRect(x, y, 2.2, 1.4);
  }
  const paths = [
    "M-70 14 Q171 149 284 242 T465 389 Q530 454 589 570",
    "M-50 325 Q120 308 221 241 T391 137 Q485 80 556 -45",
    "M-70 649 Q111 516 126 412 T259 220",
    "M211 760 Q163 551 227 449 T445 257 Q551 176 688 143",
    "M130 416 Q245 402 318 434 T492 402",
  ];
  ctx.lineJoin = "round";
  ctx.lineCap = "round";
  for (const path of paths) {
    line(path, "#b8ba9a", 9);
    line(path, "#faf3d8", 6);
  }
  ctx.restore();
  const coords = RALLIES.find((r) => r.kind === "walk").points;
  const lats = coords.map((p) => p[0]),
    lons = coords.map((p) => p[1]);
  const west = Math.min(...lons),
    south = Math.min(...lats);
  const route = new Path2D();
  coords.forEach(([lat, lon], i) => {
    const x = 118 + (lon - west) * 10900,
      y = 460 - (lat - south) * 14700;
    if (i === 0) route.moveTo(x, y);
    else route.lineTo(x, y);
  });
  ctx.lineJoin = "round";
  ctx.lineCap = "round";
  ctx.strokeStyle = "#fff5d9";
  ctx.lineWidth = 7;
  ctx.stroke(route);
  ctx.strokeStyle = "#b74d26";
  ctx.lineWidth = 3;
  ctx.stroke(route);
  function label(value, x, y, angle = 0, water = false) {
    ctx.save();
    ctx.translate(x, y);
    ctx.rotate(angle);
    ctx.textAlign = "center";
    ctx.font = water ? "italic 26px Georgia" : "600 12px Roboto, sans-serif";
    ctx.lineWidth = 4;
    ctx.strokeStyle = water ? "#add4d6" : "#dce1bf";
    ctx.strokeText(value, 0, 0);
    ctx.fillStyle = water ? "#416e79" : "#52684f";
    ctx.fillText(value, 0, 0);
    ctx.restore();
  }
  label("Lake St. Clair", 610, 455, -0.29, true);
  label("METROPARK", 309, 150, -0.16);
  label("Marsh trail", 165, 499, -0.2);
  label("Lakefront Pavilion", 409, 307, -0.08);
  for (const [x, y] of [
    [340, 269],
    [242, 462],
    [439, 227],
  ]) {
    ctx.fillStyle = "#206e86";
    ctx.strokeStyle = "#fffce8";
    ctx.lineWidth = 3;
    ctx.beginPath();
    ctx.arc(x, y, 6, 0, Math.PI * 2);
    ctx.fill();
    ctx.stroke();
  }
  const [lat, lon] = coords[0];
  const x = 118 + (lon - west) * 10900,
    y = 460 - (lat - south) * 14700;
  ctx.fillStyle = "#a73b2020";
  ctx.beginPath();
  ctx.arc(x, y, 22, 0, Math.PI * 2);
  ctx.fill();
  ctx.fillStyle = "#bc5130";
  ctx.beginPath();
  ctx.arc(x, y, 8, 0, Math.PI * 2);
  ctx.fill();
  ctx.stroke();
}
function drawRoute(canvas, points) {
  canvas.width = 640;
  canvas.height = 330;
  const ctx = canvas.getContext("2d");
  const lats = points.map((p) => p[0]),
    lons = points.map((p) => p[1]);
  const minX = Math.min(...lons),
    maxX = Math.max(...lons),
    minY = Math.min(...lats),
    maxY = Math.max(...lats);
  const xspan =
    Math.max(0.00001, maxX - minX) *
    Math.cos((((minY + maxY) / 2) * Math.PI) / 180);
  const yspan = Math.max(0.00001, maxY - minY);
  const scale = Math.min(580 / xspan, 270 / yspan);
  const xpad = (640 - xspan * scale) / 2,
    ypad = (330 - yspan * scale) / 2;
  ctx.strokeStyle = getComputedStyle(device).getPropertyValue("--accent");
  ctx.lineWidth = 2;
  ctx.beginPath();
  points.forEach(([lat, lon], i) => {
    const x =
        xpad +
        (lon - minX) * Math.cos((((minY + maxY) / 2) * Math.PI) / 180) * scale,
      y = 330 - ypad - (lat - minY) * scale;
    if (i === 0) ctx.moveTo(x, y);
    else ctx.lineTo(x, y);
  });
  ctx.stroke();
  ctx.fillStyle = ctx.strokeStyle;
  points.forEach(([lat, lon]) => {
    ctx.beginPath();
    ctx.arc(
      xpad +
        (lon - minX) * Math.cos((((minY + maxY) / 2) * Math.PI) / 180) * scale,
      330 - ypad - (lat - minY) * scale,
      3,
      0,
      Math.PI * 2,
    );
    ctx.fill();
  });
}
function reset() {
  for (const key of Object.keys(state)) delete state[key];
  Object.assign(state, defaults, { shortcuts: [...defaults.shortcuts] });
  for (const key of Object.keys(jobs)) delete jobs[key];
  page = "home";
  query = "";
  tab = "All";
  save();
  renderShell();
  renderPage();
  toast("Demo settings reset");
}
function dispatch(cmd) {
  const [verb, id] = cmd.split("-");
  if (verb === "start") {
    startJob(id);
    return;
  }
  if (["pause", "stop", "error"].includes(verb)) {
    const job = jobs[id];
    if (!job) {
      toast("Start a demo session first");
      return;
    }
    job.status =
      verb === "pause"
        ? job.status === "Paused"
          ? "Running"
          : "Paused"
        : verb === "stop"
          ? "Stopped"
          : "Error";
    job.detail =
      verb === "error"
        ? "Demo connection interrupted. Start again to retry."
        : job.status === "Stopped"
          ? "Stopped by you."
          : job.detail;
    updateProgress();
    return;
  }
  if (verb === "invite") {
    document.querySelector("#party-code").value = id;
    toast("Sample invite filled in");
    return;
  }
  if (verb === "share") {
    toast(`Demo request prepared for ${defenders[Number(id)].gym}`);
    return;
  }
  if (cmd === "return") {
    defenders.shift();
    renderPage();
    toast("Defender returned in the demo");
    return;
  }
  if (cmd === "join") {
    const code = document.querySelector("#party-code").value;
    if (!/^\d{9}$/.test(code)) {
      toast("Enter a 9-digit party code");
      return;
    }
    toast("Joined the sample party");
    return;
  }
  if (cmd === "walk" || cmd === "teleport") {
    const parts = String(state.coordinates || "42.578, -82.795")
      .split(",")
      .map((v) => Number(v.trim()));
    if (
      parts.length !== 2 ||
      parts.some((n) => !Number.isFinite(n)) ||
      Math.abs(parts[0]) > 90 ||
      Math.abs(parts[1]) > 180
    ) {
      toast("Enter valid latitude, longitude");
      return;
    }
    document.querySelector(".map-location").textContent = parts
      .map((n) => n.toFixed(3) + "°")
      .join(" · ");
    panel.hidden = true;
    toast(cmd === "walk" ? "Walking preview started" : "Demo location updated");
    return;
  }
  if (cmd === "export") {
    const blob = new Blob([JSON.stringify(state, null, 2)], {
      type: "application/json",
    });
    const url = URL.createObjectURL(blob);
    const a = document.createElement("a");
    a.href = url;
    a.download = "pgrazor-demo-settings.json";
    a.click();
    setTimeout(() => URL.revokeObjectURL(url), 1000);
    toast("Demo settings exported");
    return;
  }
  if (cmd === "reset") reset();
}
document.addEventListener("click", (event) => {
  const b = event.target.closest("button");
  if (!b) return;
  if (b.dataset.design) {
    state.design = b.dataset.design;
    state.theme = designs[state.design].theme;
    state.light = state.theme === "light";
    save();
    renderShell();
    renderPage();
  } else if (b.dataset.device) {
    state.device = b.dataset.device;
    save();
    renderShell();
  } else if (b.dataset.open) {
    openPage(b.dataset.open);
  } else if (b.dataset.tab) {
    tab = b.dataset.tab;
    page = "home";
    query = "";
    renderShell();
    renderPage();
  } else if (b.dataset.toggle) {
    const key = b.dataset.toggle;
    if (key === "light")
      state.theme = state.theme === "dark" ? "light" : "dark";
    else state[key] = !state[key];
    state.light = state.theme === "light";
    save();
    renderShell();
    renderPage();
  } else if (b.dataset.mode) {
    state.routeMode = b.dataset.mode;
    save();
    renderPage();
  } else if (b.dataset.rally !== undefined) {
    state.rally = Number(b.dataset.rally);
    openPage("rally");
  } else if (b.dataset.move) {
    const [i, delta] = b.dataset.move.split(",").map(Number);
    [state.shortcuts[i], state.shortcuts[i + delta]] = [
      state.shortcuts[i + delta],
      state.shortcuts[i],
    ];
    save();
    renderShell();
    renderPage();
    content.querySelector(`[data-move="${i + delta},${delta}"]`)?.focus();
  } else if (b.dataset.action) dispatch(b.dataset.action);
});
content.addEventListener("input", (e) => {
  if (e.target.id === "search") {
    query = e.target.value;
    renderResults();
  }
  const key = e.target.dataset.setting;
  if (!key) return;
  state[key] =
    e.target.type === "checkbox"
      ? e.target.checked
      : e.target.type === "range" || e.target.type === "number"
        ? Number(e.target.value)
        : e.target.value;
  if (key === "loopCount")
    state[key] = Math.max(1, Math.min(20, Number(state[key]) || 1));
  if (key === "speed")
    document.querySelector("#speed-output").textContent = state.speed + " km/h";
  save();
});
content.addEventListener("change", (e) => {
  if (e.target.id === "party-radius")
    document.querySelector("#party-list").innerHTML = partyCards(
      Number(e.target.value),
    );
});
document.querySelector("#close-panel").onclick = () => {
  panel.hidden = true;
  quick.hidden = true;
  drawMap();
  document.querySelector("#launcher").focus();
};
document.querySelector("#back-button").onclick = () =>
  openPage(page === "rally" ? "rallies" : "home");
document.querySelector("#map-settings").onclick = () => openPage("home");
document.querySelector("#theme-button").onclick = () => {
  state.theme = state.theme === "dark" ? "light" : "dark";
  state.light = state.theme === "light";
  save();
  renderShell();
  renderPage();
};
document.querySelector("#text-button").onclick = () => {
  state.large = !state.large;
  save();
  renderShell();
  renderPage();
};
document.querySelector("#vgp-button").onclick = () => {
  state.vgp = !state.vgp;
  save();
  renderShell();
  toast(state.vgp ? "Demo Go Plus enabled" : "Demo Go Plus paused");
};
document.querySelector("#reset-button").onclick = reset;
document.querySelector(".wordmark").onclick = (e) => {
  e.preventDefault();
  openPage("home");
};
const launcher = document.querySelector("#launcher");
let drag = null,
  suppressClick = false;
launcher.onpointerdown = (e) => {
  drag = {
    x: e.clientX,
    y: e.clientY,
    left: launcher.offsetLeft,
    top: launcher.offsetTop,
  };
  suppressClick = false;
  launcher.setPointerCapture(e.pointerId);
};
launcher.onpointermove = (e) => {
  if (!drag) return;
  const dx = e.clientX - drag.x,
    dy = e.clientY - drag.y;
  if (Math.hypot(dx, dy) > 5) suppressClick = true;
  if (!suppressClick) return;
  launcher.style.left =
    Math.max(4, Math.min(device.clientWidth - 55, drag.left + dx)) + "px";
  launcher.style.top =
    Math.max(40, Math.min(device.clientHeight - 65, drag.top + dy)) + "px";
};
launcher.onpointerup = () => {
  drag = null;
};
launcher.onpointercancel = () => {
  drag = null;
};
launcher.onclick = () => {
  if (suppressClick) {
    suppressClick = false;
    return;
  }
  quick.hidden = !quick.hidden;
  launcher.setAttribute("aria-expanded", !quick.hidden);
};
let holdTimer, heldButton;
quick.addEventListener("pointerdown", (event) => {
  const button = event.target.closest("button");
  heldButton = null;
  if (button)
    holdTimer = setTimeout(() => {
      heldButton = button;
      toast(button.getAttribute("aria-label"));
    }, 500);
});
for (const name of ["pointerup", "pointercancel", "pointerleave"])
  quick.addEventListener(name, () => clearTimeout(holdTimer));
quick.addEventListener("click", (event) => {
  if (heldButton && heldButton.contains(event.target)) {
    event.stopPropagation();
    heldButton = null;
  }
});
document.addEventListener("keydown", (e) => {
  if (e.key === "Escape") {
    if (!panel.hidden) {
      panel.hidden = true;
      launcher.focus();
    } else quick.hidden = true;
  }
  if (e.key === "Tab" && !panel.hidden && !wideMap.matches) {
    const focusable = [
      ...panel.querySelectorAll("button:not(:disabled),input,select"),
    ].filter((el) => el.offsetParent !== null);
    const first = focusable[0],
      last = focusable.at(-1);
    if (e.shiftKey && document.activeElement === first) {
      last.focus();
      e.preventDefault();
    } else if (!e.shiftKey && document.activeElement === last) {
      first.focus();
      e.preventDefault();
    }
  }
});
setInterval(() => {
  for (const [id, j] of Object.entries(jobs)) {
    if (j.status !== "Running") continue;
    j.progress = Math.min(100, j.progress + 5);
    j.done = Math.floor((j.target * j.progress) / 100);
    j.detail =
      id === "hunting"
        ? `${j.done} / ${j.target} sample encounters checked`
        : id === "routes"
          ? `${j.done} / ${j.target} ${j.mode === "Daily Cells" ? "simulated cells" : "routes"} completed`
          : `${j.done} / ${j.target} points visited`;
    if (j.progress === 100) {
      j.status = "Completed";
      toast("Demo session complete");
    }
  }
  updateProgress();
  defenders.forEach((d) => d.age++);
  content
    .querySelectorAll("[data-age]")
    .forEach(
      (el) =>
        (el.textContent = formatAge(defenders[Number(el.dataset.age)].age)),
    );
}, 1000);
const viewSwitch = document.querySelector("#view-switch");
viewSwitch.onclick = () => {
  if (panel.hidden) openPage("home");
  else {
    panel.hidden = true;
    quick.hidden = false;
    drawMap();
  }
};
new MutationObserver(() => {
  viewSwitch.textContent = panel.hidden ? "Show main panel" : "Show quick menu";
}).observe(panel, { attributes: true, attributeFilter: ["hidden"] });
const wideMap = matchMedia("(min-width:760px)");
wideMap.addEventListener("change", () => {
  quick.hidden = !wideMap.matches || panel.hidden;
});
new MutationObserver(() =>
  launcher.setAttribute("aria-expanded", String(!quick.hidden)),
).observe(quick, { attributes: true, attributeFilter: ["hidden"] });
new ResizeObserver(() => drawMap()).observe(device);
state.light = state.theme === "light";
quick.hidden = !wideMap.matches;
launcher.setAttribute("aria-expanded", String(!quick.hidden));
renderShell();
renderPage();
