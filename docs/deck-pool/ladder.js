
"use strict";
const RAW = JSON.parse(document.getElementById("data").textContent);
const DECKS = RAW.decks;               // ordered by rank
const BYID = Object.fromEntries(DECKS.map(d => [d.uuid, d]));
const TIER_NAMES = {6:"S+",5:"S",4:"A",3:"B",2:"C",1:"D",0:"Z"};
const TIER_ORDER = [6,5,4,3,2,1,0];
const fmt1 = x => x == null ? "–" : (Math.round(x*10)/10).toFixed(1);
const fmtPct = x => x == null ? "–" : (x*100).toFixed(1) + "%";

/* ---------- state ---------- */
const state = { q:"", set:"ALL", tier:null, sel:null, sortKey:"rank", sortDir:1 };

/* ---------- filters ---------- */
function applyFilters() {
  const q = state.q.toLowerCase();
  return DECKS.filter(d =>
    (state.set === "ALL" || d.set === state.set) &&
    (state.tier === null || d.tier === state.tier) &&
    (!q || d.name.toLowerCase().includes(q) || String(d.rank) === q));
}
function chip(label, on, cls) {
  const c = document.createElement("span");
  c.className = "chip " + (cls||"") + (on ? " on" : "");
  c.textContent = label;
  return c;
}
function buildFilterChips() {
  const setBox = document.getElementById("setChips"); setBox.innerHTML = "";
  const sets = [...new Set(DECKS.map(d => d.set).filter(Boolean))];
  setBox.appendChild(chip("All sets", state.set === "ALL"));
  setBox.firstChild.onclick = () => { state.set = "ALL"; buildFilterChips(); renderAll(); };
  for (const s of sets) {
    const c = chip(s, state.set === s);
    c.onclick = () => { state.set = s; buildFilterChips(); renderAll(); };
    setBox.appendChild(c);
  }
  const tierBox = document.getElementById("tierChips"); tierBox.innerHTML = "";
  const tiers = [...new Set(DECKS.map(d => d.tier).filter(t => t != null))].sort((a,b)=>b-a);
  tierBox.appendChild(chip("All tiers", state.tier === null, "tierchip"));
  tierBox.firstChild.onclick = () => { state.tier = null; buildFilterChips(); renderAll(); };
  for (const t of tiers) {
    const c = chip(TIER_NAMES[t], state.tier === t, "tierchip t" + t);
    c.onclick = () => { state.tier = t; buildFilterChips(); renderAll(); };
    tierBox.appendChild(c);
  }
  const legend = document.getElementById("tierLegend"); legend.innerHTML = "";
  for (const t of TIER_ORDER) {
    if (!DECKS.some(d => d.tier === t)) continue;
    const c = chip(TIER_NAMES[t] + " × " + DECKS.filter(d => d.tier === t).length, false, "tierchip t" + t);
    c.style.cursor = "default"; legend.appendChild(c);
  }
}
document.getElementById("filterSearch").addEventListener("input", e => { state.q = e.target.value; renderAll(); });

/* ---------- tier colors for fills ---------- */
function tierColor(d) { const el = document.createElement("span"); el.className = "badge t" + (d.tier==null?0:d.tier); return getComputedStyle(el).getPropertyValue("--tc").trim() || "#8b93a7"; }

/* ---------- overview ---------- */
function esc(s){ const d = document.createElement("div"); d.textContent = s; return d.innerHTML; }
function renderOverview() {
  const box = document.getElementById("statCards"); box.innerHTML = "";
  const stat = (v, l, s) => { const d = document.createElement("div"); d.className = "stat";
    d.innerHTML = `<div class="v">${esc(v)}</div><div class="l">${esc(l)}</div>` + (s?`<div class="s">${esc(s)}</div>`:""); box.appendChild(d); };
  stat(DECKS.length, "decks", RAW.config.ai + " AI" + (RAW.config.seatAlternation ? ", seats alternated" : ""));
  stat(RAW.matches.toLocaleString(), "matches", RAW.config.matchesPerPairing + " per pairing");
  stat(fmt1(RAW.avgRounds), "avg rounds", RAW.draws + " draws");
  stat(fmt1(RAW.avgFidelity) + "%", "avg fidelity", "declared, play-weighted");
  if (RAW.corr) stat(fmt1(RAW.corr.rankCorrelation), "rank corr vs prev", "agreement " + fmtPct(RAW.corr.pairwiseAgreement));
  if (RAW.tierValidation) stat(fmt1(RAW.tierValidation.spearman), "tier Spearman", fmtPct(RAW.tierValidation.agreement) + " pairwise, " + RAW.tierValidation.decks + " decks");
  if (RAW.prev) stat("Δ vs prev", "previous ladder", RAW.prev.uuid.slice(0,8) + " · " + (RAW.prev.completedAt||"").slice(0,10));

  const ins = document.getElementById("insights");
  const items = [];
  const withPrev = DECKS.filter(d => d.prevScore != null);
  if (withPrev.length) {
    const up = [...withPrev].sort((a,b) => b.delta - a.delta)[0];
    const down = [...withPrev].sort((a,b) => a.delta - b.delta)[0];
    items.push(`Biggest riser: <b>${esc(up.name)}</b> ${fmt1(up.delta>=0?"+":"")+fmt1(up.delta)} (rank ${up.prevRank} → ${up.rank}).`);
    items.push(`Biggest faller: <b>${esc(down.name)}</b> ${fmt1(down.delta>=0?"+":"")+fmt1(down.delta)} (rank ${down.prevRank} → ${down.rank}).`);
  }
  // upsets: weaker deck (higher rank number) beats stronger deck ≥ 60% over ≥ 12 games
  const upsets = [];
  for (let i = 0; i < DECKS.length; i++) {
    for (let j = 0; j < DECKS.length; j++) {
      if (i === j) continue;
      const cell = RAW.h2h[i][j]; if (!cell) continue;
      const w = cell[0], n = cell[0] + cell[1];
      if (n >= 12 && j < i && w / n >= 0.6) upsets.push({a: DECKS[i], b: DECKS[j], w, n, p: w/n});
    }
  }
  upsets.sort((x, y) => (y.p - 0.5) * Math.log(y.a.rank / y.b.rank + 1) - (x.p - 0.5) * Math.log(x.a.rank / x.b.rank + 1));
  for (const u of upsets.slice(0, 4))
    items.push(`Upset: <b>${esc(u.a.name)}</b> (rank ${u.a.rank}) beats ${esc(u.b.name)} (rank ${u.b.rank}) ${u.w}-${u.n-u.w} (${fmtPct(u.p)}).`);
  if (!upsets.length) items.push("No matchup in this run had a lower-ranked deck winning ≥ 60% over ≥ 12 games.");
  const byTier = {};
  for (const d of DECKS) if (d.tier != null) (byTier[d.tier] = byTier[d.tier] || []).push(d.score);
  const sep = TIER_ORDER.filter(t => byTier[t] && byTier[t].length).map(t => TIER_NAMES[t] + " " + fmt1(byTier[t].reduce((a,b)=>a+b,0)/byTier[t].length));
  items.push("Average Aember Score by tier: " + sep.join(" · ") + (DECKS.some(d => d.tier == null) ? " (unlabelled decks excluded)" : "") + ".");
  const devsUp = allDeviations(0).filter(x => x.dev >= DEV_THRESHOLD && x.r.rank > x.c.rank).sort((a, b) => b.dev - a.dev);
  if (devsUp.length) {
    const w = devsUp[0];
    items.push(`${w.disc ? "◆ " : ""}Largest upset vs the model: <b>${esc(w.r.name)}</b> (rank ${w.r.rank}${w.r.tier != null ? ", " + TIER_NAMES[w.r.tier] : ""}) beats ${esc(w.c.name)} (rank ${w.c.rank}${w.c.tier != null ? ", " + TIER_NAMES[w.c.tier] : ""}) ${w.cell[0]}-${w.cell[1]} (${fmtPct(w.p)}) where the model expected ${fmtPct(w.exp)}.`);
  }
  ins.innerHTML = "<ul>" + items.map(i => `<li>${i}</li>`).join("") + "</ul>";
}

/* ---------- standings ---------- */
function sortVal(d, key) {
  switch (key) {
    case "rank": return d.rank;
    case "deck": return d.name.toLowerCase();
    case "set": return d.set || "";
    case "tier": return d.tier == null ? -1 : d.tier;
    case "score": return d.score;
    case "ci": return d.lo == null ? -1 : (d.hi - d.lo);
    case "wl": return d.wins - d.losses;
    case "winRate": return d.winRate;
    case "sos": return d.sos;
    case "delta": return d.delta == null ? -999 : d.delta;
    case "deltaRank": return d.deltaRank == null ? -999 : d.deltaRank;
  }
}
function renderStandings() {
  const t = document.getElementById("standingsTable"); t.innerHTML = "";
  const cols = [["rank","#"],["deck","Deck"],["set","Set"],["tier","Tier"],["score","Score ±95%"],["ci","±"],["wl","W-L"],["winRate","Win%"],["sos","SOS"],["deltaRank","Δrank"],["delta","Δscore"]];
  const thead = document.createElement("thead"); const hr = document.createElement("tr");
  for (const [k, label] of cols) {
    const th = document.createElement("th"); th.textContent = label + (state.sortKey === k ? (state.sortDir > 0 ? " ▲" : " ▼") : "");
    th.onclick = () => { if (state.sortKey === k) state.sortDir *= -1; else { state.sortKey = k; state.sortDir = k === "rank" ? 1 : -1; } renderStandings(); };
    hr.appendChild(th);
  }
  thead.appendChild(hr); t.appendChild(thead);
  const tbody = document.createElement("tbody");
  const rows = applyFilters().sort((a, b) => {
    const va = sortVal(a, state.sortKey), vb = sortVal(b, state.sortKey);
    const c = va < vb ? -1 : va > vb ? 1 : 0;
    return c * state.sortDir || a.rank - b.rank;
  });
  for (const d of rows) {
    const tr = document.createElement("tr");
    tr.className = "t" + (d.tier == null ? 0 : d.tier) + (state.sel === d.uuid ? " sel" : "");
    tr.onclick = () => selectDeck(d.uuid, true);
    const td = (html, cls) => { const c = document.createElement("td"); c.className = cls || ""; if (html instanceof Node) c.appendChild(html); else c.innerHTML = html; tr.appendChild(c); };
    td(String(d.rank), "num");
    td(esc(d.name));
    td(esc(d.set || ""));
    if (d.tier == null) td("");
    else { const b = document.createElement("span"); b.className = "badge t" + d.tier; b.textContent = TIER_NAMES[d.tier]; td(b); }
    const sc = document.createElement("span"); sc.className = "num"; sc.textContent = fmt1(d.score);
    td(sc);
    td(d.lo == null ? "" : `<span class="num" style="color:var(--faint)">±${fmt1((d.hi-d.lo)/2)}</span>`, "num");
    td(`<span class="num">${d.wins}-${d.losses}</span>`, "num");
    const bar = document.createElement("span"); bar.className = "winbar";
    const fill = document.createElement("i"); fill.style.width = (d.winRate*100).toFixed(1) + "%"; bar.appendChild(fill);
    td(`${bar.outerHTML} <span class="num">${fmtPct(d.winRate)}</span>`, "num");
    td(fmt1(d.sos), "num");
    if (d.deltaRank == null) td("", "num delta-0");
    else td(`<span class="delta-${d.deltaRank > 0 ? "up" : d.deltaRank < 0 ? "down" : "0"}">${d.deltaRank > 0 ? "▲" : d.deltaRank < 0 ? "▼" : "="} ${Math.abs(d.deltaRank)}</span>`, "num");
    if (d.delta == null) td("", "num delta-0");
    else td(`<span class="num delta-${d.delta > 0.05 ? "up" : d.delta < -0.05 ? "down" : "0"}">${d.delta > 0 ? "+" : ""}${fmt1(d.delta)}</span>`, "num");
    tbody.appendChild(tr);
  }
  t.appendChild(tbody);
}

/* ---------- svg helpers ---------- */
const DIVERGING_SPAN = 2;   // Aember Score points
const NS = "http://www.w3.org/2000/svg";
function svgEl(tag, attrs) {
  const e = document.createElementNS(NS, tag);
  for (const k in attrs) e.setAttribute(k, attrs[k]);
  return e;
}
function barChart(container, items, opts) {
  container.innerHTML = "";
  const W = opts.width || 640, bh = opts.barH || 15, gap = 1.5, padL = opts.padL || 170, padR = 46;
  const H = items.length * (bh + gap) + 20;
  const svg = svgEl("svg", { viewBox: `0 0 ${W} ${H}`, width: "100%", style: `max-width:${W}px` });
  // scale(v) is the signed length of a bar, bx0 where it starts
  let scale, bx0 = padL;
  if (opts.diverging) {
    // one scale for both directions, over at least DIVERGING_SPAN so that small moves stay small bars
    let lo = Math.min(0, ...items.map(i => i.value)), hi = Math.max(0, ...items.map(i => i.value));
    const pad = Math.max(0, DIVERGING_SPAN - (hi - lo)) / 2;
    lo -= pad; hi += pad;
    const left = padL + 50, perUnit = (W - padR - left) / (hi - lo);   // 50: the value left of a negative bar
    scale = x => x * perUnit;
    bx0 = left - lo * perUnit;
  } else {
    const vmax = Math.max(...items.map(i => Math.abs(i.value)), 0.001);
    scale = x => x / vmax * (W - padL - padR);
  }
  for (const it of items) {
    const y = it.y * (bh + gap);
    if (opts.diverging) {
      const z = svgEl("line", { x1: bx0, x2: bx0, y1: 0, y2: H, stroke: "#273040", "stroke-width": 1 });
      if (it.y === 0) svg.appendChild(z);
    }
    const r = svgEl("rect", {
      x: it.value >= 0 ? bx0 : bx0 + scale(it.value), y: y + 1,
      width: Math.max(Math.abs(scale(it.value)), 1), height: bh, rx: 2,
      fill: it.color || "var(--amber)", class: "hoverable",
    });
    if (it.tooltip) r.appendChild(svgEl("title", {})).textContent = it.tooltip;
    if (opts.onClick) r.addEventListener("click", () => opts.onClick(it));
    svg.appendChild(r);
    const t = svgEl("text", { x: opts.diverging ? 4 : 4, y: y + bh - 3 });
    t.textContent = it.label.length > (opts.labelMax || 30) ? it.label.slice(0, opts.labelMax - 1) + "…" : it.label;
    svg.appendChild(t);
    const v = svgEl("text", { x: it.value >= 0 ? bx0 + scale(it.value) + 4 : bx0 + scale(it.value) - 4, y: y + bh - 3, "text-anchor": it.value >= 0 ? "start" : "end" });
    v.textContent = it.show != null ? it.show : fmt1(it.value);
    svg.appendChild(v);
  }
  container.appendChild(svg);
}

/* ---------- sets over the last ladders ---------- */
const SET_COLORS = { CotA: "#338ced", AoA: "#e76624", WC: "#00a888", MM: "#a46ad6" };  // release order, fixed
function renderSetHistory() {
  const box = document.getElementById("setHistory");
  const history = RAW.setHistory || [];
  if (!box || history.length < 2) return;   // older pages share this script and have neither
  box.style.display = "block";
  const last = history[history.length - 1];
  const names = [...Object.keys(SET_COLORS).filter(s => last.sets[s]), ...Object.keys(last.sets).filter(s => !SET_COLORS[s])];
  const color = s => SET_COLORS[s] || "var(--dim)";
  const faded = s => state.set !== "ALL" && state.set !== s;
  const value = (p, s) => p.sets[s] ? p.sets[s].winRate * 100 : null;
  const when = p => p.completedAt.replace("T", " ").slice(0, 16);
  document.getElementById("setHistoryTitle").textContent = `Average win rate per set, last ${history.length} ladders`;
  document.getElementById("setHistoryLegend").innerHTML = names.map(s =>
    `<span><span class="sw" style="background:${color(s)}"></span>${esc(s)} · ${last.sets[s].decks} decks</span>`).join("");

  const W = 1200, H = 250, padL = 40, padR = 92, padT = 10, padB = 22;
  const all = history.flatMap(p => names.map(s => value(p, s))).filter(v => v != null);
  const ymin = Math.floor(Math.min(...all, 50) - 0.3), ymax = Math.ceil(Math.max(...all, 50) + 0.3);
  const X = i => padL + i / (history.length - 1) * (W - padL - padR);
  const Y = v => H - padB - (v - ymin) / (ymax - ymin) * (H - padT - padB);
  const svg = svgEl("svg", { viewBox: `0 0 ${W} ${H}`, width: "100%", role: "img",
    "aria-label": "Average win rate per set over the last ladders; the values are in the table below" });
  const text = (x, y, anchor, s) => { const t = svgEl("text", { x, y, "text-anchor": anchor }); t.textContent = s; svg.appendChild(t); };
  const step = ymax - ymin > 8 ? 2 : 1;
  for (let v = ymin; v <= ymax; v += step) {
    svg.appendChild(svgEl("line", { x1: padL, x2: W - padR, y1: Y(v), y2: Y(v), stroke: "#232b38" }));
    text(padL - 6, Y(v) + 3, "end", v + "%");
  }
  svg.appendChild(svgEl("line", { x1: padL, x2: W - padR, y1: Y(50), y2: Y(50), stroke: "#4a5568" }));
  history.forEach((p, i) => {
    const day = p.completedAt.slice(5, 10);
    if (i === 0 || day !== history[i - 1].completedAt.slice(5, 10)) text(X(i), H - 6, "middle", day);
  });
  const cross = svgEl("line", { y1: padT, y2: H - padB, stroke: "#5c6675", visibility: "hidden" });
  svg.appendChild(cross);
  for (const s of names) {
    const g = svgEl("g", { opacity: faded(s) ? 0.2 : 1 });
    const pts = history.map((p, i) => [i, value(p, s)]).filter(q => q[1] != null);
    g.appendChild(svgEl("polyline", { points: pts.map(q => `${X(q[0])},${Y(q[1])}`).join(" "), fill: "none",
      stroke: color(s), "stroke-width": 2, "stroke-linejoin": "round" }));
    for (const q of pts) g.appendChild(svgEl("circle", { cx: X(q[0]), cy: Y(q[1]), r: 4, fill: color(s), stroke: "var(--card)", "stroke-width": 2 }));
    svg.appendChild(g);
  }
  // end labels, pushed apart when two lines finish close together
  let floor = -Infinity;
  for (const s of [...names].sort((a, b) => value(last, b) - value(last, a))) {
    const y = Math.max(Y(value(last, s)) + 3, floor + 13);
    floor = y;
    text(X(history.length - 1) + 10, y, "start", `${s} ${value(last, s).toFixed(1)}%`);
  }
  const column = (W - padL - padR) / (history.length - 1);
  history.forEach((p, i) => {
    const hit = svgEl("rect", { x: X(i) - column / 2, y: padT, width: column, height: H - padT - padB, fill: "transparent" });
    const lines = () => [["t", `${esc(when(p))} · ${esc(p.batch.slice(0, 8))}`],
      ...names.filter(s => p.sets[s]).sort((a, b) => value(p, b) - value(p, a)).map(s => {
        const moved = i > 0 && value(history[i - 1], s) != null ? value(p, s) - value(history[i - 1], s) : null;
        return ["v", `<span style="color:${color(s)}">●</span> ${esc(s)} ${value(p, s).toFixed(1)}%` +
          (moved == null ? "" : ` (${moved > 0.05 ? "+" : ""}${fmt1(moved)})`) + ` · score ${fmt1(p.sets[s].score)}`];
      })];
    hit.addEventListener("mouseenter", e => { cross.setAttribute("x1", X(i)); cross.setAttribute("x2", X(i)); cross.setAttribute("visibility", "visible"); showTip(lines(), e.clientX, e.clientY); });
    hit.addEventListener("mousemove", e => moveTip(e.clientX, e.clientY));
    hit.addEventListener("mouseleave", () => { cross.setAttribute("visibility", "hidden"); hideTip(); });
    svg.appendChild(hit);
  });
  const holder = document.getElementById("chartSets");
  holder.innerHTML = "";
  holder.appendChild(svg);
  document.getElementById("setHistoryTable").innerHTML =
    `<thead><tr><th>ladder</th>${names.map(s => `<th>${esc(s)}</th>`).join("")}</tr></thead><tbody>` +
    [...history].reverse().map(p => `<tr><td>${esc(when(p))} · ${esc(p.batch.slice(0, 8))}</td>` +
      names.map(s => `<td>${value(p, s) == null ? "–" : value(p, s).toFixed(1) + "%"}</td>`).join("") + "</tr>").join("") + "</tbody>";
}

/* ---------- charts ---------- */
function renderCharts() {
  renderSetHistory();
  const rows = applyFilters();
  const sorted = [...rows].sort((a, b) => a.score - b.score);
  barChart(document.getElementById("chartScore"),
    sorted.map((d, i) => ({ label: `${d.rank}. ${d.name}`, value: d.score, color: tierColor(d), y: i, tooltip: `${d.name} — score ${fmt1(d.score)} (±${fmt1(d.lo==null?0:(d.hi-d.lo)/2)}), win ${fmtPct(d.winRate)}, SOS ${fmt1(d.sos)}`, show: fmt1(d.score) })),
    { width: 660, padL: 190, barH: 13, labelMax: 34, onClick: it => { const r = DECKS.find(d => `${d.rank}. ${d.name}` === it.label); if (r) selectDeck(r.uuid, false); } });

  const movers = DECKS.filter(d => d.delta != null && Math.abs(d.delta) >= 0.05)   // the rest reads as 0.0
    .sort((a, b) => a.delta - b.delta);
  barChart(document.getElementById("chartMove"),
    movers.map((d, i) => ({ label: `${d.rank}. ${d.name}`, value: d.delta, color: d.delta > 0 ? "var(--up)" : "var(--down)", y: i,
      tooltip: `${d.name} — ${fmt1(d.delta)} (rank ${d.prevRank} → ${d.rank})`, show: (d.delta>0?"+":"") + fmt1(d.delta) })),
    { width: 660, padL: 190, barH: 13, diverging: true, labelMax: 34,
      onClick: it => { const d = DECKS.find(x => `${x.rank}. ${x.name}` === it.label); if (d) selectDeck(d.uuid, false); } });
  if (!movers.length) document.getElementById("chartMove").innerHTML =
    `<div class="opp-note">${RAW.prev ? "No deck moved by 0.05 points or more." : "No previous ladder to compare with."}</div>`;

  // scatter: win rate vs SOS
  const sc = document.getElementById("chartScatter"); sc.innerHTML = "";
  const W = 640, H = 400, padL = 48, padB = 30, padT = 12, padR = 14;
  const svg = svgEl("svg", { viewBox: `0 0 ${W} ${H}`, width: "100%", style: `max-width:${W}px` });
  const xs = rows.map(d => d.winRate), ys = rows.map(d => d.sos);
  const xmin = Math.min(...xs, 0), xmax = Math.max(...xs, 1), ymin = Math.min(...ys, .45), ymax = Math.max(...ys, .56);
  const X = v => padL + (v - xmin) / Math.max(xmax - xmin, 0.001) * (W - padL - padR);
  const Y = v => H - padB - (v - ymin) / Math.max(ymax - ymin, 0.001) * (H - padT - padB);
  for (let gx = 0; gx <= 4; gx++) {
    const v = xmin + (xmax - xmin) * gx / 4;
    svg.appendChild(svgEl("line", { x1: X(v), x2: X(v), y1: padT, y2: H - padB, stroke: "#1d2430" }));
    const t = svgEl("text", { x: X(v), y: H - padB + 14, "text-anchor": "middle" }); t.textContent = Math.round(v * 100) + "%"; svg.appendChild(t);
  }
  for (let gy = 0; gy <= 3; gy++) {
    const v = ymin + (ymax - ymin) * gy / 3;
    svg.appendChild(svgEl("line", { x1: padL, x2: W - padR, y1: Y(v), y2: Y(v), stroke: "#1d2430" }));
    const t = svgEl("text", { x: padL - 4, y: Y(v) + 3, "text-anchor": "end" }); t.textContent = fmt1(v); svg.appendChild(t);
  }
  for (const d of rows) {
    const c = svgEl("circle", { cx: X(d.winRate), cy: Y(d.sos), r: 4.5, fill: tierColor(d), "fill-opacity": .85, class: "hoverable" });
    const ti = svgEl("title", {}); ti.textContent = `${d.rank}. ${d.name} — win ${fmtPct(d.winRate)}, SOS ${fmt1(d.sos)}, score ${fmt1(d.score)}`; c.appendChild(ti);
    c.addEventListener("click", () => selectDeck(d.uuid, false));
    svg.appendChild(c);
  }
  const xt = svgEl("text", { x: (padL + W - padR) / 2, y: H - 2, "text-anchor": "middle" }); xt.textContent = "win rate"; svg.appendChild(xt);
  const yt = svgEl("text", { x: 10, y: padT + 4 }); yt.textContent = "SOS"; svg.appendChild(yt);
  sc.appendChild(svg);

  // tier averages
  const tb = document.getElementById("chartTier"); tb.innerHTML = "";
  const byTier = {};
  for (const d of rows) if (d.tier != null) (byTier[d.tier] = byTier[d.tier] || []).push(d.score);
  const items = TIER_ORDER.filter(t => byTier[t]).map(t => ({ label: TIER_NAMES[t], value: byTier[t].reduce((a, b) => a + b, 0) / byTier[t].length, color: tierColor({tier: t}), y: itemsY(t), tooltip: `${TIER_NAMES[t]}: ${byTier[t].length} decks, avg score ${fmt1(byTier[t].reduce((a,b)=>a+b,0)/byTier[t].length)}`, show: fmt1(byTier[t].reduce((a,b)=>a+b,0)/byTier[t].length) }));
  function itemsY(t) { return TIER_ORDER.indexOf(t); }
  barChart(tb, items, { width: 400, padL: 46, barH: 24 });
}

/* ---------- deck finder + detail ---------- */
const dInput = document.getElementById("deckSearch");
const dResults = document.getElementById("deckResults");
let dIdx = -1, dMatches = [];
dInput.addEventListener("input", () => { showDeckResults(dInput.value); });
dInput.addEventListener("keydown", e => {
  if (!dMatches.length) return;
  if (e.key === "ArrowDown") { dIdx = Math.min(dIdx + 1, dMatches.length - 1); paintResults(); e.preventDefault(); }
  else if (e.key === "ArrowUp") { dIdx = Math.max(dIdx - 1, 0); paintResults(); e.preventDefault(); }
  else if (e.key === "Enter") { const d = dMatches[Math.max(dIdx, 0)]; pickDeck(d); }
  else if (e.key === "Escape") { dResults.style.display = "none"; }
});
function showDeckResults(q) {
  q = q.trim().toLowerCase();
  dMatches = q ? DECKS.filter(d => d.name.toLowerCase().includes(q) || String(d.rank) === q || (d.tier != null && TIER_NAMES[d.tier].toLowerCase() === q)).slice(0, 30) : [];
  dIdx = dMatches.length ? 0 : -1;
  paintResults();
}
function paintResults() {
  dResults.innerHTML = ""; dResults.style.display = dMatches.length ? "block" : "none";
  dMatches.forEach((d, i) => {
    const o = document.createElement("div"); o.className = "opt" + (i === dIdx ? " act" : "");
    const rk = document.createElement("span"); rk.className = "rk t" + (d.tier == null ? 0 : d.tier); rk.textContent = d.rank;
    const nm = document.createElement("span"); nm.textContent = d.name;
    const tg = document.createElement("span"); tg.style.cssText = "color:var(--faint);font-size:11px;margin-left:auto";
    tg.textContent = [d.set, d.tier != null ? TIER_NAMES[d.tier] : null].filter(Boolean).join(" · ");
    o.appendChild(rk); o.appendChild(nm); o.appendChild(tg);
    o.onclick = () => pickDeck(d);
    dResults.appendChild(o);
  });
}
function pickDeck(d) { selectDeck(d.uuid, false); dResults.style.display = "none"; dInput.value = d.name; dInput.blur(); }
document.addEventListener("click", e => { if (!e.target.closest(".deckfinder")) dResults.style.display = "none"; });

function selectDeck(uuid, scroll) {
  state.sel = uuid;
  renderStandings(); renderDeckDetail();
  const box = document.getElementById("deckDetail");
  if (scroll) box.scrollIntoView({ block: "start" });
}
function renderDeckDetail() {
  const box = document.getElementById("deckDetail");
  const d = BYID[state.sel];
  if (!d) { box.style.display = "none"; return; }
  box.style.display = "block";
  box.innerHTML = "";
  const row = i => RAW.h2h[DECKS.indexOf(d)][i];

  const head = document.createElement("div"); head.className = "dd-head";
  const nm = document.createElement("span"); nm.className = "name"; nm.textContent = `${d.rank}. ${d.name}`;
  const tag = document.createElement("span"); tag.style.color = "var(--dim)";
  tag.textContent = [d.set, d.tier != null ? "tier " + TIER_NAMES[d.tier] : null, "from batch " + RAW.batchUuid.slice(0, 8)].filter(Boolean).join(" · ");
  head.appendChild(nm); head.appendChild(tag); box.appendChild(head);

  const chips = document.createElement("div"); chips.className = "dd-chips";
  const pill = (l, v) => { const p = document.createElement("span"); p.className = "pill"; p.innerHTML = `<span class="l">${esc(l)}</span>${esc(v)}`; chips.appendChild(p); };
  pill("Aember Score", `${fmt1(d.score)} ±${fmt1(d.lo==null?0:(d.hi-d.lo)/2)}`);
  pill("Record", `${d.wins}-${d.losses}${d.draws ? "-" + d.draws : ""} (${fmtPct(d.winRate)})`);
  pill("SOS", fmt1(d.sos));
  pill("Bradley-Terry", fmt1(d.bradleyTerry || null));
  if (d.prevScore != null) pill("vs prev ladder", `Δ ${d.delta > 0 ? "+" : ""}${fmt1(d.delta)} · rank ${d.prevRank} → ${d.rank}`);
  box.appendChild(chips);

  const grid = document.createElement("div"); grid.className = "dd-grid";

  // per-opponent table
  const opBox = document.createElement("div"); opBox.className = "dd-box";
  const h = document.createElement("h3"); h.style.cssText = "margin:0 0 8px;font-size:13px;color:var(--dim)"; h.textContent = "Matchups (this run)"; opBox.appendChild(h);
  const ot = document.createElement("table"); ot.className = "opptable";
  const thead = document.createElement("thead"); const hr = document.createElement("tr");
  for (const x of ["#", "Opponent", "Set", "Tier", "W-L", "Win%"]) { const th = document.createElement("th"); th.textContent = x; hr.appendChild(th); }
  thead.appendChild(hr); ot.appendChild(thead);
  const tbody = document.createElement("tbody");
  const opps = DECKS.map((o, i) => ({ o, cell: row(i) })).filter(x => x.cell);
  let best = null, worst = null;
  for (const x of opps) { const n = x.cell[0] + x.cell[1]; const p = n ? x.cell[0] / n : -1; if (best === null || p > best.p) best = { ...x, p }; if (worst === null || p < worst.p) worst = { ...x, p }; }
  for (const { o, cell } of opps) {
    const tr = document.createElement("tr");
    if (best && o.uuid === best.o.uuid && (cell[0] + cell[1]) >= 10) tr.className = "best";
    if (worst && o.uuid === worst.o.uuid && (cell[0] + cell[1]) >= 10) tr.className = "worst";
    tr.onclick = () => selectDeck(o.uuid, true);
    const td = (t, c) => { const x = document.createElement("td"); x.textContent = t; if (c) x.className = c; tr.appendChild(x); return x; };
    td(String(o.rank), "num");
    const name = td(o.name);
    const played = cell[0] + cell[1];
    const disc = discountOf(d, o, (played ? cell[0] / played : 0) - btExpected(d, o));
    if (disc) name.appendChild(discountBadge(disc, "◆"));
    td(o.set || "");
    td(o.tier != null ? TIER_NAMES[o.tier] : "");
    td(`${cell[0]}-${cell[1]}`, "num");
    const n = cell[0] + cell[1]; const p = n ? cell[0] / n : 0;
    const bar = document.createElement("span"); bar.className = "winbar"; const f = document.createElement("i"); f.style.width = (p * 100).toFixed(0) + "%"; bar.appendChild(f);
    const pc = td("", "num"); pc.appendChild(bar); pc.appendChild(document.createTextNode(" " + (n ? fmtPct(p) : "–")));
    tbody.appendChild(tr);
  }
  ot.appendChild(tbody); opBox.appendChild(ot);
  const note = document.createElement("div"); note.className = "opp-note";
  note.textContent = "Best/worst highlighted (≥10 games). Click an opponent to analyse it.";
  opBox.appendChild(note);
  grid.appendChild(opBox);

  // summary card
  const sumBox = document.createElement("div"); sumBox.className = "dd-box";
  const h2 = document.createElement("h3"); h2.style.cssText = h.style.cssText; h2.textContent = "Profile"; sumBox.appendChild(h2);
  const ul = document.createElement("ul"); ul.style.cssText = "margin:0;padding-left:18px";
  const li = html => { const x = document.createElement("li"); x.innerHTML = html; ul.appendChild(x); };
  const winsPairs = opps.filter(x => x.cell[0] > x.cell[1]).length, lostPairs = opps.filter(x => x.cell[1] > x.cell[0]).length;
  li(`Winning record against <b>${winsPairs}</b> decks, losing against <b>${lostPairs}</b>${opps.length - winsPairs - lostPairs ? `, even with ${opps.length - winsPairs - lostPairs}` : ""} (of ${opps.length}).`);
  if (best && worst && best.o !== worst.o) {
    li(`Best matchup: ${esc(best.o.name)} (${fmtPct(best.p)}). Worst: ${esc(worst.o.name)} (${fmtPct(worst.p)}).`);
  }
  const sameSet = opps.filter(x => x.o.set === d.set);
  if (sameSet.length && sameSet.length < opps.length) {
    const wr = sameSet.reduce((a, x) => a + x.cell[0], 0) / Math.max(sameSet.reduce((a, x) => a + x.cell[0] + x.cell[1], 0), 1);
    const other = opps.filter(x => x.o.set !== d.set);
    const wo = other.reduce((a, x) => a + x.cell[0], 0) / Math.max(other.reduce((a, x) => a + x.cell[0] + x.cell[1], 0), 1);
    li(`Win rate within ${d.set}: <b>${fmtPct(wr)}</b>; cross-set: <b>${fmtPct(wo)}</b>.`);
  }
  if (d.prevScore != null) {
    li(`Moved ${d.delta > 0 ? "up" : d.delta < 0 ? "down" : "neutrally"} ${fmt1(Math.abs(d.delta))} points since the previous ladder (${esc(RAW.prev.uuid.slice(0, 8))}).`);
  }
  sumBox.appendChild(ul);
  grid.appendChild(sumBox);
  box.appendChild(grid);
}

/* ---------- deviations ---------- */
const DEV_THRESHOLD = 0.25, DEV_MIN_GAMES = 12;
/* Hand discounts (docs/deck-pool/matchup-discounts.json), same rule as tools/matchup_discounts.py; pages built
   before them carry none. */
const DISCOUNTS = new Map((RAW.discounts || []).map(e => [e.over + "|" + e.against, e]));
let devDiscounts = true;
/* The discount on r against c, whose raw deviation is raw: null without one. It only shrinks the over-performer's gap. */
function discountOf(r, c, raw) {
  let e = DISCOUNTS.get(r.uuid + "|" + c.uuid), sign = 1;
  if (!e) { e = DISCOUNTS.get(c.uuid + "|" + r.uuid); sign = -1; }
  if (!e) return null;
  const gap = raw * sign;
  return { e, raw, adj: sign * (gap > 0 ? Math.max(0, gap - e.points / 100) : gap), done: gap < DEV_THRESHOLD,
           stale: !!e.batch && e.batch !== RAW.batchUuid };
}
function countedDev(r, c, raw) {
  const d = discountOf(r, c, raw);
  return devDiscounts && d ? d.adj : raw;
}
const pp = x => `${x > 0 ? "+" : ""}${fmt1(x * 100)}pp`;
function discountLines(d) {
  return [["t", `◆ Discount of ${fmt1(d.e.points)}pp`],
          ["d", esc(d.e.reason || "") + (d.e.date ? ` (${esc(d.e.date)})` : "")],
          ["d", `raw Δ <span class="v">${pp(d.raw)}</span> · counted <span class="v">${pp(d.adj)}</span>`]]
    .concat(d.stale ? [["d", `Stale: measured on ladder ${esc(d.e.batch.slice(0, 8))}. It still counts.`]] : [])
    .concat(d.done ? [["d", "No longer needed: the raw gap is under the flag limit."]] : []);
}
function discountBadge(d, text) {
  const b = document.createElement("span");
  b.className = "disc-badge" + (d.stale ? " stale" : "") + (d.done ? " done" : "");
  b.textContent = text || `◆ −${fmt1(d.e.points)}` + (d.stale ? " stale" : "");
  b.onmouseenter = e => showTip(discountLines(d), e.clientX, e.clientY);
  b.onmouseleave = hideTip;
  return b;
}
function btExpected(d, o) {
  const a = d.bradleyTerry, b = o.bradleyTerry;
  return (a == null || b == null) ? 0.5 : a / (a + b);
}
let devSort = { key: "dev", dir: -1 };
let devDir = -1;  // -1 = row deck underperforms (default: one side of each pair), +1 = overperforms, 0 = all
function allDeviations(direction) {
  const dir = direction == null ? devDir : direction;
  const rows = applyFilters(), out = [];
  out.under = 0;   // listed for their discount although it takes them under the limit
  for (const r of rows) {
    const ri = DECKS.indexOf(r);
    for (const c of DECKS) {
      if (c === r) continue;
      const cell = RAW.h2h[ri][DECKS.indexOf(c)];
      if (!cell) continue;
      const n = cell[0] + cell[1];
      if (n < DEV_MIN_GAMES) continue;
      const p = cell[0] / n, exp = btExpected(r, c), raw = p - exp, dev = countedDev(r, c, raw);
      // A discounted matchup stays listed, marked and with its smaller Δ; without discounts nothing is marked.
      const disc = devDiscounts ? discountOf(r, c, raw) : null;
      if (Math.abs(disc ? raw : dev) < DEV_THRESHOLD || (dir !== 0 && Math.sign(raw) !== dir)) continue;
      out.push({ r, c, cell, n, p, exp, dev, disc });
      if (Math.abs(dev) < DEV_THRESHOLD) out.under++;
    }
  }
  return out;
}
function renderDevChips() {
  const box = document.getElementById("devChips"); box.innerHTML = "";
  const opts = [[-1, "▼ under-performing"], [1, "▲ over-performing"], [0, "all"]];
  for (const [v, label] of opts) {
    const c = chip(label, devDir === v, v === 1 ? "tierchip t4" : v === -1 ? "tierchip t0" : "");
    c.onclick = () => { devDir = v; renderDevChips(); renderDeviations(); };
    box.appendChild(c);
  }
  const gap = document.createElement("span"); gap.style.width = "14px"; box.appendChild(gap);
  for (const [v, label] of [[true, "◆ with discounts"], [false, "without discounts"]]) {
    const c = chip(label, devDiscounts === v);
    c.onclick = () => { devDiscounts = v; renderDevChips(); renderDeviations(); renderMatrix(); renderOverview(); };
    box.appendChild(c);
  }
}
function renderDeviations() {
  const t = document.getElementById("devTable"); t.innerHTML = "";
  const pairs = allDeviations();
  const val = (x, k) => {
    switch (k) {
      case "dev": return Math.abs(x.dev);
      case "p": return x.p;
      case "exp": return x.exp;
      case "games": return x.n;
      case "rank": return x.r.rank;
      case "opprank": return x.c.rank;
      case "set": return x.r.set || "";
      case "oppset": return x.c.set || "";
      case "tier": return x.r.tier == null ? -1 : x.r.tier;
      case "opptier": return x.c.tier == null ? -1 : x.c.tier;
      case "deck": return x.r.name.toLowerCase();
      case "opp": return x.c.name.toLowerCase();
    }
  };
  const cols = [["deck", "Deck"], ["set", "Set"], ["tier", "Tier"], ["opprank", "vs #"], ["opp", "Opponent"], ["oppset", "Set"], ["opptier", "Tier"], ["games", "Games"], ["p", "Observed"], ["exp", "Expected"], ["dev", "Δ"]];
  const thead = document.createElement("thead"); const hr = document.createElement("tr");
  for (const [k, label] of cols) {
    const th = document.createElement("th"); th.textContent = label + (devSort.key === k ? (devSort.dir > 0 ? " ▲" : " ▼") : "");
    th.style.cursor = "pointer";
    th.onclick = () => { if (devSort.key === k) devSort.dir *= -1; else { devSort.key = k; devSort.dir = (k === "deck" || k === "opp") ? 1 : -1; } renderDeviations(); };
    hr.appendChild(th);
  }
  thead.appendChild(hr); t.appendChild(thead);
  const tbody = document.createElement("tbody");
  pairs.sort((a, b) => (val(a, devSort.key) < val(b, devSort.key) ? -1 : val(a, devSort.key) > val(b, devSort.key) ? 1 : 0) * devSort.dir);
  for (const x of pairs) {
    const tr = document.createElement("tr");
    const td = (t, c) => { const d = document.createElement("td"); d.textContent = t; if (c) d.className = c; tr.appendChild(d); return d; };
    const name = td(`${x.r.rank}. ${x.r.name}`);
    const go = document.createElement("button"); go.type = "button"; go.className = "goto"; go.textContent = "↗";
    go.title = "Open in deck analysis"; go.setAttribute("aria-label", `Open ${x.r.name} in deck analysis`);
    go.onclick = () => selectDeck(x.r.uuid, true);
    name.appendChild(go);
    td(x.r.set || "");
    td(x.r.tier != null ? TIER_NAMES[x.r.tier] : "");
    td(String(x.c.rank), "num");
    td(x.c.name);
    td(x.c.set || "");
    td(x.c.tier != null ? TIER_NAMES[x.c.tier] : "");
    td(String(x.n), "num");
    const pc = td("", "num");
    const bar = document.createElement("span"); bar.className = "winbar";
    const f = document.createElement("i"); f.style.width = (x.p * 100).toFixed(0) + "%"; bar.appendChild(f);
    pc.appendChild(bar); pc.appendChild(document.createTextNode(" " + fmtPct(x.p)));
    td(fmtPct(x.exp), "num");
    const delta = td(pp(x.dev), "num delta-" + (x.dev > 0 ? "up" : "down"));
    if (x.disc) delta.appendChild(discountBadge(x.disc));
    tbody.appendChild(tr);
  }
  if (!pairs.length) {
    const tr = document.createElement("tr"); const td = document.createElement("td");
    td.colSpan = cols.length; td.style.cssText = "text-align:left;color:var(--dim);padding:10px";
    td.textContent = "No matchup deviates this far from the rating model under the current filters.";
    tr.appendChild(td); tbody.appendChild(tr);
  }
  t.appendChild(tbody);
  document.getElementById("devNote").textContent =
    `${pairs.length} matchups shown (direction chips + deck filters). Expected win rate comes from this run's Bradley-Terry ` +
    `ratings — the same model behind the Aember Score — so a flag means the ranking did not predict this matchup. ` +
    `Default shows the under-performing side only, so every matchup appears once (switch to "all" to see both directions). ` +
    `Threshold: |Δ| ≥ ${Math.round(DEV_THRESHOLD * 100)}pp with ≥ ${DEV_MIN_GAMES} games; at ${RAW.config.matchesPerPairing} games per pairing ` +
    `noise is roughly ±9pp, so treat flags as strong signals to probe with more games, not proofs.` +
    discountNote(pairs.under);
}
function discountNote(under) {
  if (!DISCOUNTS.size) return " No hand discounts in this ladder.";
  let text = devDiscounts
    ? ` ◆ marks a hand discount (${DISCOUNTS.size} in this ladder): Δ is counted after it, and ${under} of the matchups ` +
      `shown ${under === 1 ? "is" : "are"} under the limit because of one (at the bottom when sorted by Δ; click Δ to turn the order round).`
    : ` Discounts are off: every Δ is shown in full and none is marked (${DISCOUNTS.size} in this ladder).`;
  const old = [...DISCOUNTS.values()].filter(e => e.batch && e.batch !== RAW.batchUuid).length;
  if (old) text += ` ${old} stale (measured on an earlier ladder); they still count.`;
  const done = [];
  for (const e of DISCOUNTS.values()) {
    const r = BYID[e.over], c = BYID[e.against];
    const cell = RAW.h2h[DECKS.indexOf(r)][DECKS.indexOf(c)];
    const n = cell ? cell[0] + cell[1] : 0;
    if (n >= DEV_MIN_GAMES && discountOf(r, c, cell[0] / n - btExpected(r, c)).done) done.push(`${r.name} vs ${c.name}`);
  }
  if (done.length) text += ` No longer needed: ${done.join("; ")}.`;
  return text;
}

/* ---------- floating tooltip (native <title> is slow and often suppressed) ---------- */
const tip = document.createElement("div"); tip.id = "tip"; document.body.appendChild(tip);
let tipCell = null;
function showTip(lines, x, y) {
  tip.innerHTML = lines.map(l => `<div class="${l[0]}">${l[1]}</div>`).join("");
  tip.style.display = "block";
  moveTip(x, y);
}
function moveTip(x, y) {
  const pad = 14, w = tip.offsetWidth, h = tip.offsetHeight;
  let left = x + pad, top = y + pad;
  if (left + w > window.innerWidth - 8) left = x - w - pad;
  if (top + h > window.innerHeight - 8) top = y - h - pad;
  tip.style.left = Math.max(8, left) + "px";
  tip.style.top = Math.max(8, top) + "px";
}
function hideTip() { tip.style.display = "none"; tipCell = null; }
function deckLine(d) {
  return `${esc(String(d.rank))}. ${esc(d.name)}` +
    [d.set, d.tier != null ? TIER_NAMES[d.tier] : null].filter(Boolean).map(s => " · " + esc(s)).join("");
}

/* ---------- matrix ---------- */
function heat(winRate, games) {
  if (!games) return "background:#141a24";
  const t = Math.min(1, Math.abs(winRate - 0.5) * 2.4);
  if (winRate >= 0.5) return `background:rgba(76,195,138,${(0.10 + 0.55 * t).toFixed(2)})`;
  return `background:rgba(229,83,75,${(0.10 + 0.55 * t).toFixed(2)})`;
}
function renderMatrix() {
  const t = document.getElementById("matrixTable"); t.innerHTML = "";
  const rows = applyFilters();
  const thead = document.createElement("thead"); const hr = document.createElement("tr");
  const thd = document.createElement("th"); thd.className = "rowhead"; thd.textContent = "deck ↓ vs →"; hr.appendChild(thd);
  for (const c of DECKS) {
    const th = document.createElement("th");
    th.textContent = c.rank;
    if (c.tier != null) { th.classList.add("tc", "t" + c.tier); th.style.setProperty("--tc", tierColor(c)); }
    th.dataset.col = c.uuid;
    if (c.set) { const s = document.createElement("span"); s.className = "setmark"; s.textContent = c.set[0]; th.appendChild(s); }
    hr.appendChild(th);
  }
  thead.appendChild(hr); t.appendChild(thead);
  const tbody = document.createElement("tbody");
  for (const r of rows) {
    const tr = document.createElement("tr"); tr.dataset.row = r.uuid;
    const th = document.createElement("th"); th.className = "rowhead t" + (r.tier == null ? 0 : r.tier); th.dataset.row = r.uuid;
    const mh = document.createElement("span"); mh.className = "mh";
    const rk = document.createElement("span"); rk.textContent = r.rank + ".";
    const nm = document.createElement("span"); nm.textContent = r.name;
    mh.appendChild(rk); mh.appendChild(nm);
    if (r.set) { const s = document.createElement("span"); s.className = "st"; s.textContent = r.set; mh.appendChild(s); }
    if (r.tier != null) { const b = document.createElement("span"); b.className = "badge t" + r.tier; b.textContent = TIER_NAMES[r.tier]; mh.appendChild(b); }
    th.appendChild(mh);
    th.onclick = () => selectDeck(r.uuid, false);
    tr.appendChild(th);
    const ri = DECKS.indexOf(r);
    for (const c of DECKS) {
      const td = document.createElement("td"); td.dataset.row = r.uuid; td.dataset.col = c.uuid;
      if (c.uuid === r.uuid) { td.textContent = "—"; td.style.background = "transparent"; }
      else {
        const cell = RAW.h2h[ri][DECKS.indexOf(c)];
        if (cell) {
          const n = cell[0] + cell[1], p = cell[0] / n;
          const exp = btExpected(r, c), dev = p - exp;
          td.textContent = `${cell[0]}-${cell[1]}`;
          const shown = countedDev(r, c, dev);
          if (n >= DEV_MIN_GAMES && Math.abs(shown) >= DEV_THRESHOLD) {
            const m = document.createElement("span");
            m.className = "devm " + (shown > 0 ? "up" : "down");
            m.textContent = shown > 0 ? "▲" : "▼";
            td.appendChild(m);
          }
          if (discountOf(r, c, dev)) {
            const m = document.createElement("span"); m.className = "devm disc"; m.textContent = "◆";
            td.appendChild(m);
          }
          td.style.cssText = heat(p, n);
          td.className = p >= .5 ? "mheat-hi" : "mheat-lo";
          td.onclick = () => selectDeck(r.uuid, false);
        } else { td.textContent = "·"; td.style.background = "transparent"; }
      }
      tr.appendChild(td);
    }
    tbody.appendChild(tr);
  }
  t.appendChild(tbody);
  const HIGHLIGHT_SEL = "td[data-col], th[data-col], th.rowhead[data-row]";
  t.addEventListener("mouseover", e => {
    const el = e.target.closest && e.target.closest(HIGHLIGHT_SEL);
    if (!el || el === tipCell) return;
    tipCell = el;
    const col = el.dataset.col, row = el.dataset.row;
    if (col) t.querySelectorAll(`td[data-col="${col}"]`).forEach(x => x.classList.add("hl"));
    if (col && row) {
      const rh = t.querySelector(`th.rowhead[data-row="${row}"]`);
      if (rh) rh.classList.add("hl");
      const ch = t.querySelector(`thead th[data-col="${col}"]`);
      if (ch) ch.classList.add("hl");
    }
    if (el.tagName === "TD" && col) {
      const r = BYID[row], c = BYID[col];
      const ri = DECKS.indexOf(r), ci = DECKS.indexOf(c);
      const cell = ri >= 0 && ci >= 0 ? RAW.h2h[ri][ci] : null;
      if (!cell) { hideTip(); return; }
      const n = cell[0] + cell[1], p = cell[0] / n;
      const exp = btExpected(r, c), dev = p - exp;
      const lines = [
        ["t", `${deckLine(r)} vs ${deckLine(c)}`],
        ["d", `this run: <span class="v">${cell[0]}-${cell[1]}</span> (${fmtPct(p)}, ${n} games)`],
      ];
      if (n >= DEV_MIN_GAMES)
        lines.push(["d", `model expected <span class="v">${fmtPct(exp)}</span> — Δ <span class="v">${dev > 0 ? "+" : ""}${(dev * 100).toFixed(0)}pp</span>${Math.abs(countedDev(r, c, dev)) >= DEV_THRESHOLD ? " (flagged)" : ""}`]);
      const disc = discountOf(r, c, dev);
      if (disc) lines.push(...discountLines(disc));
      showTip(lines, e.clientX, e.clientY);
    } else {
      const d = BYID[col || row];
      if (!d) { hideTip(); return; }
      showTip([["t", deckLine(d)],
               ["d", `score <span class="v">${fmt1(d.score)}</span> · win ${fmtPct(d.winRate)} · SOS ${fmt1(d.sos)}`]],
              e.clientX, e.clientY);
    }
  });
  t.addEventListener("mousemove", e => { if (tip.style.display === "block") moveTip(e.clientX, e.clientY); });
  t.addEventListener("mouseout", e => {
    const el = e.target.closest && e.target.closest(HIGHLIGHT_SEL);
    if (el && tipCell === el && !(e.relatedTarget && el.contains(e.relatedTarget))) hideTip();
    const col = el && el.dataset.col;
    if (!col) return;
    t.querySelectorAll(`td[data-col="${col}"]`).forEach(x => x.classList.remove("hl"));
    const rh = t.querySelector(`th.rowhead[data-row="${el.dataset.row}"]`);
    if (rh) rh.classList.remove("hl");
    const ch = t.querySelector(`thead th[data-col="${col}"]`);
    if (ch) ch.classList.remove("hl");
  });
  const lg = document.getElementById("matrixLegend"); lg.innerHTML = "";
  const mk = (label, css) => { const s = document.createElement("span"); const sw = document.createElement("span"); sw.className = "sw"; sw.style.cssText = css; s.appendChild(sw); s.appendChild(document.createTextNode(label)); return s; };
  lg.appendChild(mk("row deck wins big", heat(1, 1)));
  lg.appendChild(mk("row deck wins slight", heat(0.55, 1)));
  lg.appendChild(mk("even", heat(0.5, 1)));
  lg.appendChild(mk("row deck loses slight", heat(0.45, 1)));
  lg.appendChild(mk("row deck loses big", heat(0, 1)));
  lg.appendChild(document.createElement("span")).innerHTML =
    '<span class="devm up">▲</span>/<span class="devm down">▼</span> = matchup deviates ≥ '
    + Math.round(DEV_THRESHOLD * 100) + "pp from the rating model (▲ row deck overperforms, ▼ underperforms; see <a href='#deviations'>Matchup deviations</a>)";
  lg.appendChild(document.createElement("span")).innerHTML = '<span class="devm disc">◆</span> = discounted by hand';
  lg.appendChild(document.createTextNode(" Cells are W-L from the row deck's perspective; columns are opponents by rank. Hover a column to highlight it; click a name/cell to analyse that deck."));
}

/* ---------- boot ---------- */
function renderAll() { renderStandings(); renderCharts(); renderMatrix(); renderDevChips(); renderDeviations(); renderOverview(); }
document.getElementById("pageTitle").textContent = RAW.title;
document.getElementById("pageMeta").textContent =
  `batch ${RAW.batchUuid.slice(0, 8)} · completed ${RAW.completedAt || "?"} · ${RAW.matches.toLocaleString()} matches · ${RAW.config.matchesPerPairing}/pairing · ${RAW.config.ai} AI${RAW.config.seatAlternation ? " · seats alternated" : ""}`;
buildFilterChips();
renderAll();
