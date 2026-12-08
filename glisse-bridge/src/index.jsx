/* Sound Beat × glisse 1.0.2 — every glisse component, mounted onto the app's existing DOM.
   ONE React root; every control is a portal into a small host element, so the whole UI mounts at once.
   The app's own logic is never replaced: glisse controls drive the original buttons / inputs. */
import "glisse/styles.css";
import "./bridge.css";
import { createRoot } from "react-dom/client";
import { createPortal } from "react-dom";
import { memo, useCallback, useEffect, useLayoutEffect, useMemo, useRef, useState, useSyncExternalStore } from "react";
import {
  Glass, Button, TabBar, Switch, Checkbox, Slider, SegmentedControl, Select, RadioGroup, Combobox,
  Sheet, ScrollArea, ContextMenu, Modal, Dialog, Input, SearchField, Progress, Spinner, Toolbar,
} from "glisse";

/* calmer, "premium" motion: scales every glisse spring (1 = glisse default). localStorage sb2.mot overrides */
try { const m = parseFloat(JSON.parse(localStorage.getItem("sb2.mot"))); window.SB_MOTION = m >= 0.4 && m <= 1.5 ? m : 0.68; } catch (e) { window.SB_MOTION = 0.68; }
window.SB_GLISSE = true;

const $ = (s, r = document) => r.querySelector(s);
const $$ = (s, r = document) => [...r.querySelectorAll(s)];
const raf = requestAnimationFrame;
const fa = () => (window.sbCfg || {}).lang !== "en";
const tr = (a, b) => (fa() ? a : b);
const gl = (n) => { try { return (0, eval)(`typeof ${n}!=="undefined"?${n}:null`); } catch (e) { return null; } }; // reads the app's global const/let

/* ================= registry: one root, many portals ================= */
const mounts = new Map(); let regSet = null, regT = 0, uid = 0;
const flushReg = () => { regT = 0; regSet && regSet(new Map(mounts)); };
function mountAt(owner, host, node) {
  const key = ++uid; mounts.set(key, { owner, host, node });
  if (!regT) regT = raf(flushReg); return key;
}
function sweepMounts() {
  let d = false; for (const [k, m] of mounts) if (!m.owner.isConnected) { mounts.delete(k); d = true; }
  if (d && !regT) regT = raf(flushReg);
}
const Portal = memo(({ host, node }) => createPortal(node, host));
function Registry() {
  const [m, set] = useState(() => new Map(mounts));
  regSet = set; useLayoutEffect(() => { set(new Map(mounts)); }, []);
  return <>{[...m].map(([k, v]) => <Portal key={k} host={v.host} node={v.node} />)}</>;
}
const hostOf = new WeakMap(); // upgraded element -> its host (put back if the app rewrites the element)
function makeHost(el, cls, { inside = true, first = true } = {}) {
  const host = document.createElement("span"); host.className = cls; host.dataset.sbg = "1";
  if (inside) { first ? el.insertBefore(host, el.firstChild) : el.appendChild(host); host.dataset.in = "1"; hostOf.set(el, host); } else el.after(host);
  return host;
}

/* ================= subscribing to the DOM without re-rendering everything ================= */
const watch = (el, opts, evs = []) => (cb) => {
  const mo = new MutationObserver(cb); if (opts) mo.observe(el, opts);
  evs.forEach((e) => el.addEventListener(e, cb, true));
  return () => { mo.disconnect(); evs.forEach((e) => el.removeEventListener(e, cb, true)); };
};
const useEl = (el, opts, evs, snap) => useSyncExternalStore(useMemo(() => watch(el, opts, evs), [el]), snap);
const bodySub = (cb) => { const mo = new MutationObserver(cb); mo.observe(document.body, { attributes: true, attributeFilter: ["class"] }); return () => mo.disconnect(); };
const useMin = () => useSyncExternalStore(bodySub, () => document.body.classList.contains("sb-min"));

/* ================= ephemeral UI store (what #sheet is being shown as) ================= */
const ui = { mode: null, menu: null, ask: null, ctx: null, k: 0 }; const uiSubs = new Set();
const setUI = (p) => { Object.assign(ui, p, { k: ui.k + 1 }); uiSubs.forEach((f) => f()); };
const useUI = () => useSyncExternalStore((f) => { uiSubs.add(f); return () => uiSubs.delete(f); }, () => ui.k);
const closeSheetQuiet = () => { const s = $("#sheet"); s && s.classList.remove("on"); $("#scrim")?.classList.remove("on"); };
const closeSheetApp = () => { try { window.closeSheet ? window.closeSheet() : closeSheetQuiet(); } catch (e) {} };

let lastTheme = "";
function syncTheme() {
  const b = document.body, light = b.classList.contains("sb-light");
  const flat = b.classList.contains("sb-gl-flat");
  const key = light + "|" + flat + "|" + (b.getAttribute("style") || "");
  if (key === lastTheme) return; lastTheme = key;
  /* glisse's own switch: frosted, tinted and lit at the rim, but bending nothing (cheap). Settings > Glass refraction turns bending on */
  if (flat) document.documentElement.setAttribute("data-glisse-refraction", "off"); else document.documentElement.removeAttribute("data-glisse-refraction");
  const th = light ? "light" : "dark";
  if (document.documentElement.dataset.theme !== th) document.documentElement.dataset.theme = th;
  const a = getComputedStyle(b).getPropertyValue("--a").trim();
  if (a) { document.documentElement.style.setProperty("--lg-fill", a); document.documentElement.style.setProperty("--lg-on", a); }
  if (!b.classList.contains("sb-gl")) b.classList.add("sb-gl");
}

function Lazy({ when, children }) { const seen = useRef(false); if (when) seen.current = true; return seen.current ? children : null; }

/* ================= Glass behind the three floating surfaces ================= */
const GLASS_SEL = "#mini, #toast, #sb-err";
function upGlass(el) {
  if (el.dataset.glg) return; el.dataset.glg = "1";
  if (getComputedStyle(el).position === "static") el.style.position = "relative";
  const host = makeHost(el, "sbg");
  mountAt(el, host, <Glass variant="regular" tint={el.id === "sb-err" ? "rgba(255,69,58,.5)" : undefined} />);
}

/* ================= Button ================= */
const BTN_SEL = ".cbtn:not(.hd *):not(#plly .cbtn):not(#sb-full .cbtn), .back:not(.hd *), #tabs .sbtn, .rbtn, .sb-close, #sb-shareclose";
const snapBtn = (el) => { const c = el.cloneNode(true); c.querySelector(":scope>[data-sbg]")?.remove(); return (c.querySelector("svg")?.outerHTML || "") + "|" + c.textContent.trim() + "|" + (el.getAttribute("aria-label") || ""); };
const parseBtn = (s) => { const [svg, text, aria] = [s.slice(0, s.indexOf("|")), "", ""]; return null; };
function ButtonP({ el }) {
  const sig = useEl(el, { childList: true, attributes: true, attributeFilter: ["class", "aria-label"] }, [], () => snapBtn(el));
  const i = sig.indexOf("</svg>|"); const svg = i >= 0 ? sig.slice(0, i + 6) : "";
  const rest = (i >= 0 ? sig.slice(i + 7) : sig.slice(1)); const k = rest.lastIndexOf("|");
  const label = rest.slice(0, k), aria = rest.slice(k + 1);
  const big = el.matches("#tabs .sbtn");
  return (
    <Button type="button" size="lg" variant={el.matches(".sb-close,#sb-shareclose") ? "filled" : "glass"}
      icon={svg ? <span className="sbg-ic" dangerouslySetInnerHTML={{ __html: svg }} /> : undefined}
      aria-label={aria || label || el.id || "button"}
      style={big ? { width: 54, height: 54, borderRadius: 27 } : undefined}>
      {label || undefined}
    </Button>
  );
}
function upBtn(el) {
  if (el.dataset.glb) return; el.dataset.glb = "1";
  mountAt(el, makeHost(el, "sbg-bt"), <ButtonP el={el} />);
}

/* ================= Toolbar (page headers) + Sidebar trigger ================= */
const btnItem = (b) => { const c = b.cloneNode(true); c.querySelector("[data-sbg]")?.remove(); const svg = c.querySelector("svg")?.outerHTML || "";
  return { label: b.getAttribute("aria-label") || c.textContent.trim() || b.dataset.go || b.id || "action",
    icon: svg ? <span className="sbg-ic" dangerouslySetInnerHTML={{ __html: svg }} /> : undefined, onSelect: () => b.click() }; };
function ToolbarP({ hd }) {
  useEl(hd, { childList: true }, [], () => hd.children.length + "|" + hd.textContent.length);
  const kids = [...hd.children].filter((n) => !n.dataset.sbg);
  const left = [], right = [];
  kids.forEach((n) => {
    if (n.matches("button")) left.push(btnItem(n));
    else if (n.matches(".grp")) [...n.children].filter((x) => x.matches("button,.pill")).forEach((x) => right.push(btnItem(x)));
    else left.push({ lead: n.outerHTML });
  });
  const draw = (it, i) => it.lead ? <div className="sbg-lead" key={"l" + i} dangerouslySetInnerHTML={{ __html: it.lead }} />
    : <Button key={i} type="button" size="lg" variant="glass" icon={it.icon} aria-label={it.label} onClick={it.onSelect}>{it.icon ? undefined : it.label}</Button>;
  return <div className="sbg-hdrow"><div className="sbg-hdl">{left.map(draw)}</div><div className="sbg-hdr">{right.length > 0 && <Toolbar aria-label="Sound Beat" items={[right]} />}</div></div>;
}
function upHd(hd) {
  if (hd.dataset.glb) return; hd.dataset.glb = "1";
  mountAt(hd, makeHost(hd, "sbg-bt sbg-tb"), <ToolbarP hd={hd} />);
}

/* ================= TabBar ================= */
function Tabs({ nav }) {
  const min = useMin();
  const sig = useEl(nav, { childList: true }, [], () => $$(":scope>button[data-tab]", nav).map((b) => b.dataset.tab + (b.classList.contains("on") ? "*" : "") + (b.style.display === "none" ? "x" : "") + b.textContent.trim()).join(","));
  useEffect(() => { const mos = $$(":scope>button[data-tab]", nav).map((b) => { const mo = new MutationObserver(() => bumpTabs()); mo.observe(b, { attributes: true, attributeFilter: ["class", "style"] }); return mo; }); return () => mos.forEach((m) => m.disconnect()); }, [nav, sig]);
  const [, setV] = useState(0); bumpTabs = () => setV((v) => v + 1);
  const btns = $$(":scope>button[data-tab]", nav).filter((b) => b.style.display !== "none");
  const active = btns.find((b) => b.classList.contains("on")) || btns[0];
  const all = btns.map((b) => ({ value: b.dataset.tab, label: b.querySelector("span")?.textContent || "", icon: <span className="sbg-ic" dangerouslySetInnerHTML={{ __html: b.querySelector("svg")?.outerHTML || "" }} /> }));
  const items = all;
  const homeBtn = btns.find((b) => b.dataset.tab === "home");
  const wrap = useRef(null); const [w, setW] = useState(0);
  useLayoutEffect(() => { const r = wrap.current; const ro = new ResizeObserver(() => setW(Math.round(r.getBoundingClientRect().width))); ro.observe(r); return () => ro.disconnect(); }, []);
  // the expanded capsule width = the whole row minus the search button; measured only while expanded and remembered,
  // so when the bar opens again the Home/Library capsule is rebuilt at its full size (not at the collapsed 64px).
  const [fullW, setFullW] = useState(0);
  useLayoutEffect(() => {
    const t = nav.parentElement;
    const calc = () => { if (document.body.classList.contains("sb-min")) return; const sb = t.querySelector(".sbtn"); const v = t.clientWidth - (sb ? sb.offsetWidth : 58) - 10; if (v > 150) setFullW(Math.round(v)); };
    calc(); const ro = new ResizeObserver(calc); ro.observe(t); window.addEventListener("resize", calc);
    return () => { ro.disconnect(); window.removeEventListener("resize", calc); };
  }, [nav]);
  const fw = useRef(0); if (!min && w > 150) fw.current = w;
  const base = fullW || fw.current || w;
  const tw = base ? Math.max(48, Math.floor((base - 8) / Math.max(items.length, 1))) : 72;
  const hb = homeBtn || active;
  return (
    <div ref={wrap} style={{ "--sbg-tw": tw + "px", width: "100%" }}>
      {min && hb
        ? <div className="sbg-minbtn"><Button type="button" size="lg" variant="glass" aria-label="Home"
            icon={<span className="sbg-ic" dangerouslySetInnerHTML={{ __html: hb.querySelector("svg")?.outerHTML || "" }} />}
            onClick={() => window.sbBarOpen && window.sbBarOpen()} style={{ width: 60, height: 60, borderRadius: 30 }} /></div>
        : <TabBar aria-label="Sound Beat" items={items} value={active?.dataset.tab ?? null}
            onValueChange={(v) => { const b = btns.find((x) => x.dataset.tab === v); if (b && !b.classList.contains("on")) b.click(); }} />}
    </div>
  );
}
let bumpTabs = () => {};
function upTabs() { const nav = $("#tabs .pillnav"); if (!nav || nav.dataset.gl) return; nav.dataset.gl = "1"; mountAt(nav, makeHost(nav, "sbg-tabs", { first: false }), <Tabs nav={nav} />); }

/* ================= SearchField ================= */
function upSearch() {
  const q = $("#q"); if (!q || q.dataset.gl) return; q.dataset.gl = "1";
  const box = q.closest(".sbox"); if (!box) return; box.classList.add("sbg-box");
  mountAt(box, makeHost(box, "sbg-search", { first: false }),
    <SearchField aria-label={q.placeholder || "Search"} placeholder={q.placeholder || undefined} defaultValue={q.value} autoComplete="off"
      onValueChange={(v) => { q.value = v; q.dispatchEvent(new Event("input", { bubbles: true })); }} style={{ maxWidth: "none", width: "100%" }} />);
}

/* ================= controls inside the original element ================= */
const fire = (el, ...t) => t.forEach((x) => el.dispatchEvent(new Event(x, { bubbles: true })));
const rowLabel = (el, f) => el.closest(".sb-row")?.querySelector(".rl label, label")?.textContent?.trim().slice(0, 60) || f;
const stop = (e) => e.stopPropagation();
function SwitchP({ input }) {
  const on = useEl(input, { attributes: true, attributeFilter: ["checked", "disabled"] }, ["change"], () => input.checked + "|" + input.disabled);
  return <Switch checked={on.startsWith("true")} disabled={input.disabled} aria-label={rowLabel(input, "toggle")}
    onCheckedChange={(v) => { input.checked = v; fire(input, "input", "change"); }} />;
}
function CheckP({ input }) {
  const on = useEl(input, { attributes: true, attributeFilter: ["checked", "disabled"] }, ["change"], () => input.checked + "|" + input.disabled);
  return <Checkbox checked={on.startsWith("true")} disabled={input.disabled} aria-label={rowLabel(input, "select")}
    onCheckedChange={(v) => { input.checked = v; fire(input, "input", "change"); }} />;
}
function SliderP({ input }) {
  const snap = useEl(input, { attributes: true, attributeFilter: ["style", "value", "min", "max", "disabled"] }, ["input", "change"], () => [input.value, input.min, input.max, input.disabled].join("|"));
  const [v, mn, mx] = snap.split("|"); const dirty = useRef(false); const t = useRef(0);
  const commit = () => { if (dirty.current) { dirty.current = false; fire(input, "change"); } };
  return (
    <div className="sbg-slw" onPointerUp={commit} onPointerCancel={commit} onKeyUp={() => { clearTimeout(t.current); t.current = setTimeout(commit, 250); }}>
      <Slider value={+v} min={+mn} max={+mx} step={+input.step || 1} disabled={input.disabled} aria-label={rowLabel(input, input.id === "seek" ? "Seek" : input.id === "vol" ? "Volume" : "slider")}
        onValueChange={(x) => { input.value = String(x); dirty.current = true; fire(input, "input"); }} />
    </div>
  );
}
function SegP({ seg }) {
  const sig = useEl(seg, { childList: true }, [], () => $$(":scope>button", seg).map((b) => (b.classList.contains("on") ? "*" : "") + b.textContent).join(","));
  const [, setV] = useState(0);
  useEffect(() => { const mos = $$(":scope>button", seg).map((b) => { const mo = new MutationObserver(() => setV((x) => x + 1)); mo.observe(b, { attributes: true, attributeFilter: ["class"] }); return mo; }); return () => mos.forEach((m) => m.disconnect()); }, [seg, sig]);
  const bs = $$(":scope>button", seg); const on = bs.find((b) => b.classList.contains("on"));
  const val = (b, i) => b.dataset.v ?? String(i);
  const wrap = useRef(null); const [w, setW] = useState(0);
  useLayoutEffect(() => { const r = wrap.current; const ro = new ResizeObserver(() => setW(Math.round(r.getBoundingClientRect().width))); ro.observe(r); return () => ro.disconnect(); }, []);
  const tw = w ? Math.floor(w / Math.max(bs.length, 1)) : 84;
  return (
    <div ref={wrap} style={{ "--sbg-tw": tw + "px", width: "100%" }}>
      <SegmentedControl aria-label={rowLabel(seg, "options")}
        items={bs.map((b, i) => ({ value: val(b, i), label: <span dangerouslySetInnerHTML={{ __html: b.innerHTML }} /> }))}
        value={on ? val(on, bs.indexOf(on)) : null}
        onValueChange={(v) => { const b = bs.find((x, i) => val(x, i) === v); b && b.click(); }} />
    </div>
  );
}
function EqSelect({ box }) {
  const pills = $$("[data-ep]", box); const [v, setV] = useState("");
  return <Select aria-label={tr("پریست اکولایزر", "Equalizer preset")} value={v} style={{ width: "100%" }}
    items={[{ value: "", label: tr("پریست…", "Preset…"), disabled: true }, ...pills.map((p) => ({ value: p.dataset.ep, label: p.textContent.trim() }))]}
    onValueChange={(x) => { setV(x); pills.find((p) => p.dataset.ep === x)?.click(); }} />;
}
function mountCtl(el, node, cls) {
  if (el.dataset.gl) return; el.dataset.gl = "1"; el.classList.add("sbg-src");
  const host = makeHost(el, cls, { first: false, inside: el.tagName !== "INPUT" }); host.addEventListener("click", stop); host.addEventListener("input", stop);
  mountAt(el, host, node);
}
function upControls(root) {
  const q = (sel) => (root === document ? $$(sel) : [...(root.matches?.(sel) ? [root] : []), ...$$(sel, root)]);
  q("#sb-card label.sw, #sb-panel label.sw").forEach((l) => {
    const i = $("input[type=checkbox]", l); if (!i) return;
    i.hasAttribute("data-f") ? mountCtl(l, <CheckP input={i} />, "sbg-ck") : mountCtl(l, <SwitchP input={i} />, "sbg-sw");
  });
  q("#sb-card input[type=range], #sb-panel input[type=range], #vol, #seek").filter((i) => !i.closest(".lg-slider")).forEach((i) => mountCtl(i, <SliderP input={i} />, "sbg-sl"));
  q("#sb-card .seg, #sb-panel .seg").forEach((s) => mountCtl(s, <SegP seg={s} />, "sbg-seg"));
  q("#sb-card [data-ep]").forEach((p) => { const box = p.parentElement; if (box && !box.dataset.gl) mountCtl(box, <EqSelect box={box} />, "sbg-sel"); });
}

/* ================= mini-player progress + spinners ================= */
function MiniProg({ el }) {
  const w = useEl(el, { attributes: true, attributeFilter: ["style"] }, [], () => el.style.width || "0%");
  return <Progress aria-label="Progress" value={parseFloat(w) || 0} max={100} />;
}
function upMini() { const p = $("#mProg"); if (!p || p.dataset.gl) return; p.dataset.gl = "1"; const mini = p.parentElement; mini.classList.add("sbg-hasprog"); mountAt(p, makeHost(mini, "sbg-mprog", { first: false }), <MiniProg el={p} />); }
function upSpin(root) {
  const els = root === document ? $$(".lymsg, .empty") : [...(root.matches?.(".lymsg, .empty") ? [root] : []), ...$$(".lymsg, .empty", root)];
  els.forEach((e) => { if (e.dataset.glsp || !/Searching|Scanning|در حال|جستجو/.test(e.textContent)) return; e.dataset.glsp = "1"; mountAt(e, makeHost(e, "sbg-spin"), <Spinner size="md" aria-label="Loading" />); });
}

/* ================= #sheet shown as Sheet / Menu (⋯) / Modal (text) / ContextMenu ================= */
let anchor = null, capture = null;
document.addEventListener("click", (e) => {
  const t = e.target.closest?.("[data-more],[data-plmenu],#pMore,#lMore,#pMore *,#lMore *");
  if (t) {
    const r = (t.closest("[data-more],[data-plmenu],#pMore,#lMore") || t).getBoundingClientRect(); anchor = { r, t: Date.now() };
    if (ui.mode === "menu") setUI({ mode: null });
  }
}, true);
function readMenu(sheet) {
  const items = []; let title = "";
  [...sheet.children].forEach((n) => {
    if (n.classList.contains("sh-title")) title = n.textContent.trim();
    else if (n.classList.contains("sep")) { if (items.length && items[items.length - 1] !== "separator") items.push("separator"); }
    else if (n.matches(".mi[data-act]")) {
      const sv = n.querySelector("svg");
      items.push({ label: n.querySelector("span")?.textContent.trim() || n.textContent.trim(), destructive: n.classList.contains("dim") && /trash|حذف|Delete|Remove/i.test(n.textContent),
        icon: sv ? <span className="sbg-ic" dangerouslySetInnerHTML={{ __html: sv.outerHTML }} /> : undefined, onSelect: () => { setUI({ mode: null }); n.click(); } });
    }
  });
  while (items[items.length - 1] === "separator") items.pop();
  return { items, title };
}
let menuAt = 0;
function tryMenu(s) { // open the ⋯ menu the moment the app fills #sheet (no waiting for the next frame)
  if (capture || !anchor || Date.now() - anchor.t > 900 || !s.querySelector(".mi[data-act]")) return false;
  const m = readMenu(s); const a = anchor;
  if (!m.items.length) return false;
  anchor = null; menuAt = Date.now(); closeSheetQuiet(); setUI({ mode: "menu", menu: { ...m, r: a.r } }); return true;
}
function onSheetClass(recs) {
  const s = $("#sheet"); if (!s) return;
  if (recs && recs.some((r) => r.type === "childList") && tryMenu(s)) return;
  if (!s.classList.contains("on")) { if (ui.mode === "sheet") setUI({ mode: null }); return; }
  if (Date.now() - menuAt < 600 && ui.mode === "menu") { closeSheetQuiet(); return; }
  if (capture) { const m = readMenu(s); const cb = capture; capture = null; anchor = null; closeSheetQuiet(); cb(m); return; }
  if (ui.mode === "modal") return;
  if (s.querySelector("#tin")) { setUI({ mode: "modal", ask: { title: s.querySelector(".sh-title")?.textContent.trim() || "", value: s.querySelector("#tin").value || "" } }); return; }
  if (tryMenu(s)) return;
  anchor = null; setUI({ mode: "sheet" });
}

const detect = (el) => el.querySelector("[data-act=srt]") ? "sort" : el.querySelector("[data-act=om]") ? "offset" : (el.querySelector("[data-act=topl],[data-act=newpl]") && !el.querySelector("[data-act=pAdd]")) ? "addpl" : null;
const clickAct = (el, sel) => el.querySelector(sel)?.click();
function SheetSpecial({ el, kind }) {
  const title = el.querySelector(".sh-title")?.textContent.trim() || "";
  let body = null;
  if (kind === "sort") {
    const its = $$("[data-act=srt]", el);
    body = <RadioGroup aria-label={title} items={its.map((b) => ({ value: b.dataset.k, label: b.textContent.replace("✓", "").trim() }))}
      value={its.find((b) => b.textContent.includes("✓"))?.dataset.k ?? null} onValueChange={(k) => clickAct(el, `[data-act=srt][data-k="${k}"]`)} />;
  } else if (kind === "offset") {
    const cur = parseFloat(el.querySelector(".kv")?.textContent) || 0;
    body = (<>
      <div className="sbg-offval">{(cur >= 0 ? "+" : "−") + Math.abs(cur).toFixed(1)}s</div>
      <div className="sbg-offbtns">
        <Button size="lg" onClick={() => clickAct(el, "[data-act=om]")}>−0.5s</Button>
        <Button size="lg" onClick={() => clickAct(el, "[data-act=op]")}>+0.5s</Button>
      </div>
      <div className="sbg-unit">{tr("ثانیه — تأخیر یا تقدم متن", "seconds — shift the lyrics earlier / later")}</div>
      {el.querySelector("[data-act=relyr]") && <Button onClick={() => clickAct(el, "[data-act=relyr]")} style={{ marginTop: 14 }}>{el.querySelector("[data-act=relyr]").textContent.trim()}</Button>}
    </>);
  } else if (kind === "addpl") {
    const its = $$("[data-act=topl]", el).map((b) => ({ value: b.dataset.id, label: b.querySelector("span")?.textContent.trim() || b.textContent.trim() }));
    body = (<>
      <Combobox aria-label={title} placeholder={tr("جستجوی پلی‌لیست…", "Find a playlist…")} items={its} empty={tr("پلی‌لیستی پیدا نشد", "No playlist found")}
        onValueChange={(id) => id && clickAct(el, `[data-act=topl][data-id="${id}"]`)} style={{ maxWidth: "none", width: "100%" }} />
      {el.querySelector("[data-act=newpl]") && <Button variant="filled" onClick={() => clickAct(el, "[data-act=newpl]")} style={{ marginTop: 14 }}>{el.querySelector("[data-act=newpl]").textContent.trim()}</Button>}
    </>);
  }
  return <div className="sbg-special"><div className="sbg-sh-title">{title}</div>{body}</div>;
}
function SheetHost() {
  useUI(); const el = $("#sheet");
  useEl(el, { childList: true, characterData: true, subtree: true }, [], () => el.children.length + "|" + el.textContent);
  const kind = detect(el);
  useLayoutEffect(() => { kind ? (el.dataset.glc = kind) : delete el.dataset.glc; });
  const adopt = useCallback((d) => { if (d) { d.appendChild(el); return () => { document.body.appendChild(el); }; } }, [el]);
  return (
    <Sheet open={ui.mode === "sheet"} aria-label="Menu" onOpenChange={(o) => { if (!o) closeSheetApp(); }}>
      {kind && <SheetSpecial el={el} kind={kind} />}
      <ScrollArea className="sbg-sheetscroll" style={{ maxHeight: "min(66vh,620px)" }}><div ref={adopt} /></ScrollArea>
    </Sheet>
  );
}
function MenuHost() {
  useUI();
  const open = ui.mode === "menu" && !!ui.menu;
  const keep = useRef(null), [, force] = useState(0);
  if (open) keep.current = { m: ui.menu };
  useEffect(() => { if (open || !keep.current) return; const t = setTimeout(() => { keep.current = null; force((x) => x + 1); }, 170); return () => clearTimeout(t); }, [open, ui.k]);
  if (!keep.current) return null;
  const m = keep.current.m, r = m.r;
  const W = Math.min(212, innerWidth - 16);
  const toRight = r.left + r.width / 2 > innerWidth / 2;
  const left = Math.max(8, Math.min(innerWidth - W - 8, toRight ? r.right - W : r.left));
  const below = innerHeight - r.bottom >= Math.min(320, r.top);
  const pos = below ? { top: r.bottom + 6, maxHeight: innerHeight - r.bottom - 18 } : { bottom: innerHeight - r.top + 6, maxHeight: r.top - 14 };
  const first = m.items[0] && m.items[0] !== "separator" && /^(like|unlike|پسند|برداشتن)/i.test(m.items[0].label || "");
  return (
    <div className={"sbg-lmwrap" + (open ? "" : " out")} key={ui.k} onPointerDown={(e) => { if (e.target === e.currentTarget) setUI({ mode: null }); }}>
      <div className={"sbg-lm" + (below ? "" : " up") + (toRight ? " r" : "")} role="menu" aria-label={m.title || "Menu"} style={{ left, width: W, ...pos }}>
        {m.items.map((it, i) => it === "separator" ? <div className="sbg-lm-sep" key={i} />
          : <button type="button" role="menuitem" key={i} className={"sbg-lm-it" + (it.destructive ? " dz" : "") + (first && i === 0 ? " first" : "")} style={{ "--i": i }} onClick={it.onSelect}>
              {it.icon && <span className="sbg-lm-ic">{it.icon}</span>}<span>{it.label}</span></button>)}
      </div>
    </div>
  );
}
function ModalHost() {
  useUI(); const a = ui.ask; const val = useRef("");
  useEffect(() => { val.current = a?.value || ""; }, [ui.k]);
  const done = () => { const v = val.current.trim(); const t = $("#tin"); if (!t) return; t.value = v; $("#sheet [data-act=tok]")?.click(); setUI({ mode: null }); };
  const cancel = () => { setUI({ mode: null }); closeSheetApp(); };
  return (
    <Modal open={ui.mode === "modal"} onOpenChange={(o) => { if (!o && ui.mode === "modal") cancel(); }} title={a?.title || ""} size="lg"
      footer={<><Button onClick={cancel}>{tr("انصراف", "Cancel")}</Button><Button variant="filled" onClick={done}>{tr("تأیید", "OK")}</Button></>}>
      <Input key={ui.k} aria-label={a?.title || "Name"} placeholder={a?.title || ""} defaultValue={a?.value || ""} autoFocus maxLength={60}
        onValueChange={(v) => { val.current = v; }} onKeyDown={(e) => { if (e.key === "Enter") { e.preventDefault(); done(); } }} style={{ maxWidth: "none" }} />
    </Modal>
  );
}
/* long-press / right-click on a song row -> glisse ContextMenu, same items as the ⋯ */
let ctxSwallow = 0;
document.addEventListener("contextmenu", (e) => {
  const row = e.target.closest?.(".row[data-p]"); if (!row || !row.querySelector("[data-more]")) return;
  e.preventDefault(); e.stopPropagation(); ctxSwallow = 0;
  const x = e.clientX, y = e.clientY;
  capture = (m) => { if (m.items.length) setUI({ ctx: { items: m.items, title: m.title, x, y } }); };
  row.querySelector("[data-more]").click();
  ctxSwallow = Date.now() + 900; // the press that opened the menu must not also play the song
}, true);
document.addEventListener("click", (e) => { if (Date.now() < ctxSwallow && e.target.closest?.(".row")) { e.stopImmediatePropagation(); e.preventDefault(); } }, true);
function ContextHost() {
  useUI(); const c = ui.ctx; const ref = useRef(null);
  useEffect(() => {
    if (!c) return;
    const root = ref.current?.firstElementChild; if (!root) return;
    const t = setTimeout(() => root.dispatchEvent(new MouseEvent("contextmenu", { bubbles: true, cancelable: true, clientX: c.x, clientY: c.y, button: 2 })), 30);
    return () => clearTimeout(t);
  }, [ui.k]);
  return <div ref={ref} className="sbg-ctxhost"><ContextMenu aria-label={c?.title || "Menu"} items={c?.items || []} onOpenChange={(o) => { if (!o) ui.ctx = null; }} /></div>;
}

/* ================= Dialog: confirm destructive actions ================= */
const dlg = { open: false, title: "", desc: "", go: null }; const dlgSubs = new Set();
const setDlg = (p) => { Object.assign(dlg, p); dlgSubs.forEach((f) => f()); };
const useDlg = () => useSyncExternalStore((f) => { dlgSubs.add(f); return () => dlgSubs.delete(f); }, () => dlg.open + dlg.title);
document.addEventListener("click", (e) => {
  const b = e.target.closest?.("[data-del],[data-act=pldel],[data-act=rmpl]");
  if (!b || b.dataset.glok) return; if (b.matches("[data-del]") && b.dataset.arm) return;
  e.stopImmediatePropagation(); e.preventDefault(); const file = b.matches("[data-del]");
  setDlg({ open: true, title: file ? tr("حذف این آهنگ؟", "Delete this song?") : b.dataset.act === "pldel" ? tr("حذف پلی‌لیست؟", "Delete playlist?") : tr("حذف از این پلی‌لیست؟", "Remove from this playlist?"),
    desc: file ? tr("فایل از گوشی پاک می‌شود و برگشتی ندارد.", "The file is removed from your phone. You can’t undo this.") : tr("این کار قابل بازگشت نیست.", "You can’t undo this."),
    go: () => { if (file) b.dataset.arm = "1"; b.dataset.glok = "1"; b.click(); delete b.dataset.glok; } });
}, true);
function DialogHost() {
  useDlg(); const close = () => setDlg({ open: false });
  return <Dialog open={dlg.open} onOpenChange={(o) => { if (!o) close(); }} title={dlg.title} description={dlg.desc}
    actions={<><Button onClick={close}>{tr("انصراف", "Cancel")}</Button><Button destructive onClick={() => { const g = dlg.go; close(); g && g(); }}>{tr("حذف", "Delete")}</Button></>} />;
}

/* ================= boot ================= */
function Host() {
  useUI(); useDlg();
  /* the pop-ups are built the first time they are needed, not at launch (they pre-render hidden glass) */
  return (<><Registry />
    <Lazy when={ui.mode === "sheet"}><SheetHost /></Lazy>
    <MenuHost />
    <Lazy when={!!ui.ctx}><ContextHost /></Lazy>
    <Lazy when={ui.mode === "modal"}><ModalHost /></Lazy>
    <Lazy when={dlg.open}><DialogHost /></Lazy>
  </>);
}
function scan(root) {
  const q = (sel) => (root === document ? $$(sel) : [...(root.matches?.(sel) ? [root] : []), ...$$(sel, root)]);
  q(GLASS_SEL).forEach(upGlass); q(".hd").forEach(upHd); q(BTN_SEL).forEach(upBtn);
  if (root === document || root.matches?.("#tabs") || root.querySelector?.("#tabs")) upTabs();
  upSearch(); upMini(); upControls(root); upSpin(root);
}
function boot() {
  syncTheme();
  const rootEl = document.createElement("div"); rootEl.id = "sbg-root"; document.body.appendChild(rootEl);
  createRoot(rootEl).render(<Host />);
  scan(document); sweepMounts();
  const queue = new Set(); let t = 0;
  new MutationObserver((recs) => {
    for (const m of recs) {
      const h = hostOf.get(m.target); if (h && h.parentNode !== m.target) (h.className.includes("sbg-bt") || h.className === "sbg" ? m.target.insertBefore(h, m.target.firstChild) : m.target.appendChild(h)); // the app rewrote that element: put our control back
      for (const n of m.addedNodes) if (n.nodeType === 1 && !n.dataset?.sbg && !n.closest?.("[data-sbg],#sbg-root,dialog")) queue.add(n);
    }
    if (queue.size && !t) t = raf(() => { t = 0; const q = [...queue]; queue.clear(); q.forEach((n) => n.isConnected && scan(n)); sweepMounts(); });
  }).observe(document.body, { childList: true, subtree: true });
  new MutationObserver(syncTheme).observe(document.body, { attributes: true, attributeFilter: ["class", "style"] });
  const s = $("#sheet"); if (s) new MutationObserver(onSheetClass).observe(s, { attributes: true, attributeFilter: ["class"], childList: true });
  document.body.classList.add("sb-ready");
}
if (document.readyState === "loading") document.addEventListener("DOMContentLoaded", () => raf(boot)); else raf(boot);
