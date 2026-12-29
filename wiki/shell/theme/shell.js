"use strict";
{
const $ = (s, r = document) => r.querySelector(s);
const root = document.body.dataset.root.replace(/\/?$/, "/");

/* Menu on small screens */
const menu = $(".menu");
const openMenu = on => {
  document.body.classList.toggle("open", on);
  menu.setAttribute("aria-expanded", on);
};
menu.addEventListener("click", () => openMenu(!document.body.classList.contains("open")));
document.addEventListener("click", e => {
  if (!e.target.closest(".side, .menu")) openMenu(false);
});
const here = $(".side [aria-current]");
if (here) {
  const side = $(".side");
  side.scrollTop = Math.max(0, here.offsetTop - side.clientHeight / 2);
}

/* Copy button on commands and files */
for (const pre of document.querySelectorAll(".text pre")) {
  const box = document.createElement("div");
  box.className = "code";
  pre.replaceWith(box);
  const button = document.createElement("button");
  button.type = "button";
  button.textContent = "Copy";
  button.addEventListener("click", async () => {
    try {
      await navigator.clipboard.writeText(pre.textContent.trimEnd());
      button.textContent = "Copied";
    } catch {
      getSelection().selectAllChildren(pre);
      button.textContent = "Press Ctrl C";
    }
    setTimeout(() => (button.textContent = "Copy"), 2000);
  });
  box.append(pre, button);
}

/* Marks the heading you are at in the list on the right */
const toc = new Map([...document.querySelectorAll(".toc a")]
  .map(a => [document.getElementById(decodeURIComponent(a.hash.slice(1))), a]));
if (toc.size) {
  const mark = () => {
    let now = null;
    for (const [h, a] of toc) {
      if (h && h.getBoundingClientRect().top < 140) now = a;
      a.classList.remove("on");
    }
    now?.classList.add("on");
  };
  addEventListener("scroll", mark, { passive: true });
  mark();
}

/* Search: every word must appear; titles and keywords count most */
const dialog = $(".search"), input = $("#q"), hits = $("#hits"), none = $(".none");
let index, at = 0;
const words = s => s.toLowerCase().normalize("NFD").replace(/[\u0300-\u036f]/g, "")
  .split(/[^a-z0-9_]+/).filter(Boolean);
const skip = new Set("a an and are cant cannot dont not no be can do does for from how i if in is it my of on or the to what where why with you your".split(" "));

async function load() {
  if (index) return;
  const data = await (await fetch(root + "search.json")).json();
  index = data.map(s => ({ s, p: words(s.p), h: words(s.h), k: words(s.k), t: words(s.t) }));
}
/* "attunements" finds "attunement" and the other way round; one typo is forgiven in titles */
const stem = w => w.length > 3 ? w.replace(/(ies|es|s)$/, m => m === "ies" ? "y" : "") : w;
const near = (a, b) => {
  if (a.length < 5 || Math.abs(a.length - b.length) > 1) return false;
  let i = 0, j = 0, off = 0;
  while (i < a.length && j < b.length) {
    if (a[i] === b[j]) { i++; j++; continue; }
    if (++off > 1) return false;
    if (a[i] === b[j + 1] && a[i + 1] === b[j]) { i += 2; j += 2; }
    else if (a.length > b.length) i++;
    else if (a.length < b.length) j++;
    else { i++; j++; }
  }
  return off + (a.length - i) + (b.length - j) <= 1;
};
const part = (list, w, full, start, typo = 0) => {
  let best = 0;
  for (const x of list) {
    if (stem(x) === stem(w)) return full;
    if (x.startsWith(stem(w))) best = Math.max(best, start);
    else if (typo && near(w, x)) best = Math.max(best, typo);
  }
  return best;
};
function find(text) {
  const all = words(text), asked = all.filter(w => !skip.has(w));
  const need = asked.length ? asked : all;
  const out = [];
  for (const e of index) {
    let score = 0, missed = 0, seen = 0;
    for (const w of need) {
      const s = Math.max(part(e.h, w, 40, 24, 10), part(e.p, w, e.s.h ? 22 : 46, 14, 9),
        part(e.k, w, 30, 18, 8), part(e.t, w, 7, 4));
      if (s) { score += s; seen++; } else missed++;
    }
    if (!seen || missed > (need.length > 2 ? 1 : 0)) continue;
    // A setting ranks below a page that explains the same thing, unless its exact name was typed
    const low = /(^|\/)settings\//.test(e.s.u) && !/[a-z][A-Z.][A-Za-z]/.test(q.value) ? 0.45 : 1;
    out.push([low * score / (1 + missed) - (e.s.h ? 0 : -3), e.s]);
  }
  return out.sort((a, b) => b[0] - a[0]).slice(0, 14).map(x => x[1]);
}
function snippet(text, need) {
  const low = text.toLowerCase();
  let i = Math.min(...need.map(w => low.indexOf(stem(w))).filter(x => x >= 0), Infinity);
  if (i === Infinity) i = 0;
  const from = i < 50 ? 0 : low.indexOf(" ", i - 40) + 1;
  return (from ? "... " : "") + text.slice(from, from + 130) + (text.length > from + 130 ? " ..." : "");
}
function marked(node, text, need) {
  const re = new RegExp(`(${need.map(w => stem(w).replace(/\W/g, "")).join("|")})`, "ig");
  text.split(re).forEach((bit, i) => {
    if (i % 2) { const m = document.createElement("mark"); m.textContent = bit; node.append(m); }
    else node.append(bit);
  });
}
function show() {
  const text = input.value.trim();
  hits.replaceChildren();
  none.textContent = "";
  at = 0;
  if (!text || !words(text).length || !index) return;
  const need = words(text).filter(w => !skip.has(w));
  const found = find(text);
  for (const s of found) {
    const li = document.createElement("li"), a = document.createElement("a");
    a.href = root + (s.u.replace(/^\.\//, "").replace(/^\.$/, ""));
    const b = document.createElement("b"), small = document.createElement("small"), p = document.createElement("p");
    b.textContent = s.h || s.p;
    small.textContent = s.h ? s.p : s.g;
    marked(p, snippet(s.t, need), need.length ? need : words(text));
    a.append(b, small, p);
    a.addEventListener("click", () => dialog.close());
    a.addEventListener("mousemove", () => pick([...hits.children].indexOf(li), false));
    li.append(a);
    hits.append(li);
  }
  if (found.length) pick(0);
  else none.textContent = "Nothing found. Try one word, for example the name of an ability or a setting.";
}
function pick(i, scroll = true) {
  const links = [...hits.querySelectorAll("a")];
  if (!links.length) return;
  links[at]?.classList.remove("on");
  at = (i + links.length) % links.length;
  links[at].classList.add("on");
  if (scroll) links[at].scrollIntoView({ block: "nearest" });
}
async function openSearch() {
  openMenu(false);
  if (!dialog.open) dialog.showModal();
  input.select();
  try { await load(); show(); }
  catch { none.textContent = "The search could not load. Reload the page and try again."; }
}
$(".find").addEventListener("click", openSearch);
input.addEventListener("input", show);
input.addEventListener("keydown", e => {
  if (e.key === "ArrowDown" || e.key === "ArrowUp") { e.preventDefault(); pick(at + (e.key === "ArrowDown" ? 1 : -1)); }
  if (e.key === "Enter") { e.preventDefault(); hits.querySelector("a.on")?.click(); }
});
dialog.addEventListener("click", e => { if (e.target === dialog) dialog.close(); });
addEventListener("keydown", e => {
  if (e.key === "Escape") openMenu(false);
  const typing = e.target.matches?.("input, textarea");
  if ((e.key === "k" && (e.ctrlKey || e.metaKey)) || (e.key === "/" && !typing && !e.ctrlKey && !e.altKey)) {
    e.preventDefault();
    openSearch();
  }
});
}

/* A table wider than its column becomes a list, at any screen width */
const wide = [...document.querySelectorAll(".text .scroll")];
for (const box of wide) {
  const heads = [...box.querySelectorAll("thead th")].map((th) => th.textContent.trim());
  for (const tr of box.querySelectorAll("tbody tr"))
    [...tr.children].forEach((td, i) => { if (heads[i]) td.dataset.head = heads[i]; });
}
function fit() {
  for (const box of wide) box.classList.remove("list");
  for (const box of wide.filter((b) => b.scrollWidth > b.clientWidth + 1)) box.classList.add("list");
}
fit();
document.fonts.ready.then(fit);
addEventListener("resize", fit);
