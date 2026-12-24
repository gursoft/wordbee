package com.gursoft.wordbee.core

/**
 * Tarayıcıda her sayfaya eklenen betik. Görünen ve görünmek üzere olan paragrafları bulur, metni uygulamaya
 * gönderir ve çeviriyi aynı yere yazar. Yalnız metin düğümlerinin içeriğini değiştirir, sayfanın öğelerine
 * dokunmaz; böylece bağlantılar, düğmeler ve sayfanın kendi betikleri çalışmaya devam eder.
 *
 * Sayfadan uygulamaya: hello {doc, lang, sample}, tr {doc, id, items}
 * Uygulamadan sayfaya: start(doc, dil, sağdanSola), done(doc, id, çeviriler | null), show(çeviri mi), restart()
 */
object PageScript {
    const val HANDLER = "WordBeeNative"

    val source: String = """
(function () {
  'use strict';
  if (window.__wordbee) return;
  var SKIP = { SCRIPT: 1, STYLE: 1, NOSCRIPT: 1, TEXTAREA: 1, INPUT: 1, SELECT: 1, CODE: 1, PRE: 1, KBD: 1, SAMP: 1, SVG: 1, MATH: 1, CANVAS: 1, IFRAME: 1, OBJECT: 1, TEMPLATE: 1, VIDEO: 1, AUDIO: 1 };
  var LETTER = /\p{L}/u, WORD = /[\p{L}\p{N}]/u;
  var doc = Math.random().toString(36).slice(2);
  var state = new Map();        // metin düğümü -> { src, out }
  var groupsOf = new Map();     // paragraf öğesi -> görünmeyi bekleyen gruplar
  var queue = [], flying = {}, count = 0, nextId = 1;
  var used = '', on = false, shown = true, target = 'tr', rtl = false, greeted = false, dirs = new Map();

  function post(m) {
    m.doc = doc;
    var s = JSON.stringify(m);
    if (window.WordBeeNative) window.WordBeeNative.post(s);
    else if (window.webkit) window.webkit.messageHandlers.WordBeeNative.postMessage(s);
  }

  /* ---- paragrafları bulma ---- */

  function skipped(el) {
    return SKIP[el.nodeName.toUpperCase()] || el.isContentEditable || el.getAttribute('translate') === 'no' || el.classList.contains('notranslate');
  }

  function scan(root) {
    var found = [], cur = null;
    function flush() {
      if (cur && cur.nodes.some(fresh)) found.push(cur);
      cur = null;
    }
    function walk(node, block) {
      if (node.nodeType === 3) {
        if (!cur) cur = { block: block, nodes: [] };
        cur.nodes.push(node);
        return;
      }
      if (node.nodeType !== 1 && node.nodeType !== 11) return;
      if (node.nodeType === 1) {
        if (node.nodeName === 'BR' || node.nodeName === 'HR') { flush(); return; }
        if (skipped(node)) { 
          // Cümlenin içindeki kod parçası çevrilmez ama cümleden de düşmez
          if (!inline(node)) flush();
          else if (cur && node.textContent.trim() && node.textContent.length < 80) cur.nodes.push({ code: true, nodeValue: node.textContent, parentNode: node, parentElement: node });
          return;
        }
      }
      var own = node.nodeType === 1 && !inline(node);
      if (own) flush();
      var b = own ? node : block;
      if (node.shadowRoot) { watch(node.shadowRoot); walk(node.shadowRoot, b); }
      for (var c = node.firstChild; c; c = c.nextSibling) walk(c, b);
      if (own) flush();
    }
    var start = root.nodeType === 3 ? root.parentNode : root;
    // Değişen yer cümlenin ortasıysa bütün paragraf yeniden okunur
    while (start && start.nodeType === 1 && start !== document.body && inline(start)) start = start.parentNode;
    if (!start || (start.nodeType === 1 && excluded(start))) return;
    walk(start, start.nodeType === 11 ? start.host : start);
    flush();
    found.forEach(enlist);
  }

  function excluded(el) {
    for (; el && el.nodeType === 1; el = el.parentNode) if (skipped(el)) return true;
    return false;
  }

  function inline(el) {
    var d = getComputedStyle(el).display;
    return d === 'inline' || d === 'contents' || d === 'ruby';
  }

  /** Düğümün sayfadaki asıl metni */
  function raw(n) { var s = n.code ? null : state.get(n); return s ? s.src : n.nodeValue; }

  function fresh(n) {
    if (n.code) return false;
    var s = state.get(n);
    if (s && (n.nodeValue === s.out || n.nodeValue === s.src)) return false;
    return LETTER.test(n.nodeValue);
  }

  var io = new IntersectionObserver(function (list) {
    list.forEach(function (e) {
      if (!e.isIntersecting) return;
      var g = groupsOf.get(e.target);
      io.unobserve(e.target); groupsOf.delete(e.target);
      if (g) queue = queue.concat(g);
    });
    pump();
  }, { rootMargin: '80% 0px 120% 0px' });

  function enlist(g) {
    // Aynı paragraf iki kez sıraya girmesin
    g.nodes.forEach(function (n) { if (!n.code && (!state.has(n) || fresh(n))) state.set(n, { src: n.nodeValue, out: null }); });
    if (getComputedStyle(g.block).display === 'contents' && g.block.parentElement) g.block = g.block.parentElement;
    var list = groupsOf.get(g.block);
    if (list) list.push(g); else { groupsOf.set(g.block, [g]); io.observe(g.block); }
  }

  /* ---- gönderme ---- */

  function box(g) {
    return (g.nodes[0].parentElement || g.block).getBoundingClientRect();
  }

  function pump() {
    if (!on || !shown || count >= 2 || !queue.length) return;
    var h = innerHeight;
    queue = queue.filter(function (g) { return g.block.isConnected; });
    queue.forEach(function (g) { var r = box(g); g.far = r.bottom < 0 ? -r.bottom + h : r.top > h ? r.top - h : 0; g.y = r.top; });
    queue.sort(function (a, b) { return a.far - b.far || a.y - b.y; });
    var batch = [], items = [], chars = 0;
    while (queue.length && batch.length < 14 && chars < 1400) {
      var g = queue.shift();
      if (!prepare(g)) continue;
      g.at = items.length;
      items = items.concat(g.items);
      chars += g.items[0].length;
      batch.push(g);
    }
    if (!batch.length) return;
    var id = nextId++;
    flying[id] = batch; count++;
    post({ t: 'tr', id: id, items: items });
    pump();
  }

  /** Paragrafı tek cümle olarak toplar; bağlantı ve kalın yazılar ayrıca çevrilip cümlede aranır. */
  function prepare(g) {
    var weight = new Map(), base = null;
    g.nodes.forEach(function (n) {
      n.__wbFixed = !!(n.parentElement && n.parentElement.closest('sup,sub'));
      if (n.__wbFixed || n.code) return;
      var w = (weight.get(n.parentNode) || 0) + raw(n).trim().length;
      weight.set(n.parentNode, w);
      if (!base || w > weight.get(base)) base = n.parentNode;
    });
    if (!base) return false;
    var live = g.nodes.filter(function (n) { return !n.__wbFixed; });
    var pre = getComputedStyle(base).whiteSpace.indexOf('pre') === 0;
    function clean(s) { return pre ? s.replace(/[ \t]+/g, ' ') : s.replace(/\s+/g, ' '); }
    var full = clean(live.map(raw).join('')).trim();
    if (!LETTER.test(full) || full.length > 6000) return false;
    g.live = live; g.items = [full]; g.parts = [];
    if (live.filter(function (n) { return WORD.test(raw(n)); }).length > 1) live.forEach(function (n, i) {
      var s = clean(raw(n)).trim();
      if (n.parentNode === base || !WORD.test(s)) return;
      if (n.code) { g.parts.push({ i: i, src: s, code: true }); return; }
      g.parts.push({ i: i, item: g.items.length, src: s, link: !!n.parentElement.closest('a,button') });
      g.items.push(s);
    });
    return true;
  }

  /* ---- yerine yazma ---- */

  function low(s) {
    var o = '';
    for (var i = 0; i < s.length; i++) { var c = s[i].toLocaleLowerCase(target); o += c.length === 1 ? c : s[i]; }
    return o;
  }

  function edge(s, i) { return i <= 0 || i >= s.length || !WORD.test(s[i - 1]) || !WORD.test(s[i]); }

  /** Çevrilmiş parçanın cümledeki yerleri. Ekler değişebildiği için sözcük köküne de bakılır. */
  function places(hay, part) {
    var out = [], p = low(part), i = -1;
    while (out.length < 6 && (i = hay.indexOf(p, i + 1)) >= 0) {
      if (!edge(hay, i)) continue;
      var e = i + p.length;
      while (e < hay.length && WORD.test(hay[e]) && WORD.test(hay[e - 1])) e++;
      out.push([i, e]);
    }
    if (out.length) return out;
    var words = p.split(/\s+/), w = words[0], root = w.length > 4 ? w.slice(0, Math.max(4, Math.ceil(w.length * 0.65))) : w;
    if (root.length < 3) return out;
    i = -1;
    while (out.length < 6 && (i = hay.indexOf(root, i + 1)) >= 0) {
      if (i > 0 && WORD.test(hay[i - 1])) continue;
      var end = i;
      for (var k = 0; k < words.length; k++) {
        while (end < hay.length && !WORD.test(hay[end])) end++;
        while (end < hay.length && !/\s/.test(hay[end])) end++;
      }
      while (end > i && !WORD.test(hay[end - 1])) end--;
      out.push([i, end]);
    }
    return out;
  }

  function apply(g, res) {
    var full = res[g.at], live = g.live;
    if (typeof full !== 'string' || !full) return;
    // Beklerken sayfa bu yazıyı değiştirdiyse yeni hâli ayrıca sıraya girmiştir
    if (live.some(fresh)) return;
    var texts = live.map(function () { return ''; });
    if (!g.parts.length) spread(live, texts, 0, live.length, full);
    else {
      var hay = low(full), opts = [];
      g.parts.slice(0, 80).forEach(function (p, k) {
        p.tr = p.code ? p.src : res[g.at + p.item] || p.src; p.spot = null;
        places(hay, p.tr).forEach(function (s) { opts.push({ k: k, s: s[0], e: s[1], w: p.link || p.code ? 3 : 1 }); });
      });
      // Sırayı bozmadan en çok parçayı yerine oturtan eşleşme
      var best = -1;
      opts.forEach(function (o, a) {
        o.sum = o.w; o.prev = -1;
        for (var b = 0; b < a; b++) { var q = opts[b]; if (q.k < o.k && q.e <= o.s && q.sum + o.w > o.sum) { o.sum = q.sum + o.w; o.prev = b; } }
        if (best < 0 || o.sum > opts[best].sum) best = a;
      });
      for (; best >= 0; best = opts[best].prev) g.parts[opts[best].k].spot = [opts[best].s, opts[best].e];
      placeLinks(g, full);
      var pos = 0, from = 0;
      g.parts.forEach(function (p) {
        if (!p.spot) return;
        gap(live, texts, from, p.i, full.slice(pos, p.spot[0]));
        texts[p.i] += p.own ? ' ' + p.tr + ' ' : full.slice(p.spot[0], p.spot[1]);
        pos = p.spot[1]; from = p.i + 1;
      });
      gap(live, texts, from, live.length, full.slice(pos));
    }
    live.forEach(function (n, i) {
      if (n.code) return;
      var src = raw(n), t = texts[i];
      if (i === 0) t = /^\s*/.exec(src)[0] + t.replace(/^\s+/, '');
      if (i === live.length - 1) t = t.replace(/\s+${'$'}/, '') + /\s*${'$'}/.exec(src)[0];
      state.set(n, { src: src, out: t });
      if (shown) n.nodeValue = t;
    });
    if (rtl !== undefined && g.block.nodeType === 1 && !dirs.has(g.block)) {
      dirs.set(g.block, g.block.getAttribute('dir'));
      if (shown) direct(g.block, true);
    }
  }

  /** Cümlede bulunamayan bağlantı da tıklanabilir kalsın: iki komşusu arasında, özgün yerine en yakın sözcüğe konur. */
  function placeLinks(g, full) {
    var total = 0, at = g.live.map(function (n) { var t = total; total += raw(n).length; return t; });
    g.parts.forEach(function (p, k) {
      if (p.spot || !(p.link || p.code)) return;
      var lo = 0, hi = full.length;
      for (var a = k - 1; a >= 0; a--) if (g.parts[a].spot) { lo = g.parts[a].spot[1]; break; }
      for (var b = k + 1; b < g.parts.length; b++) if (g.parts[b].spot) { hi = g.parts[b].spot[0]; break; }
      var list = [], re = /[^\s]+/g, m, area = full.slice(lo, hi);
      while ((m = re.exec(area))) if (WORD.test(m[0])) list.push([lo + m.index, lo + m.index + m[0].length]);
      if (!list.length) { p.spot = [lo, lo]; p.own = true; return; }
      if (p.code) { p.spot = nearest(list, (at[p.i] / Math.max(1, total)) * full.length); return; }
      var n = Math.min(list.length, p.tr.split(/\s+/).length), want = (at[p.i] / Math.max(1, total)) * full.length, s = 0;
      for (var i = 0; i + n <= list.length; i++) if (Math.abs(list[i][0] - want) < Math.abs(list[s][0] - want)) s = i;
      var e = list[s + n - 1][1];
      while (e > list[s][0] && !WORD.test(full[e - 1])) e--;
      p.spot = [list[s][0], e];
    });
  }

  function nearest(list, want) {
    var c = list.reduce(function (a, w) { return Math.abs(w[0] - want) < Math.abs(a - want) ? w[0] : a; }, list[0][0]);
    return [c, c];
  }

  /** İki parça arasındaki yazı düz metin düğümlerine gider; orada düğüm yoksa komşu parçaya eklenir. */
  function gap(live, texts, from, to, text) {
    if (!text) return;
    var plain = [];
    for (var i = from; i < to; i++) if (!live[i].code && raw(live[i])) plain.push(i);
    if (plain.length) spread(plain.map(function (i) { return live[i]; }), texts, 0, plain.length, text, plain);
    else if (from > 0 && !live[from - 1].code) texts[from - 1] += text;
    else if (to < live.length) texts[to] = text + texts[to];
  }

  /** Metni birden çok düğüme, özgün uzunluklarıyla orantılı ve cümle sonlarına yakın yerlerden böler. */
  function spread(nodes, texts, a, b, text, map) {
    var use = [];
    for (var i = a; i < b; i++) if (WORD.test(raw(nodes[i]))) use.push(i);
    if (!use.length) use = [a];
    var total = use.reduce(function (s, i) { return s + raw(nodes[i]).length; }, 0), done = 0, pos = 0;
    use.forEach(function (i, k) {
      var end = text.length;
      if (k < use.length - 1) {
        done += raw(nodes[i]).length;
        var want = Math.round(text.length * done / total), near = -1, m, re = /[.!?…。！？]["”’)]*(\s|${'$'})|\s/g;
        while ((m = re.exec(text))) {
          var c = m.index + m[0].length, cost = Math.abs(c - want) * (m[0].length > 1 ? 0.25 : 1);
          if (c > pos && (near < 0 || cost < near)) { near = cost; end = c; }
        }
      }
      texts[map ? map[i] : i] += text.slice(pos, end);
      pos = end;
    });
  }

  function direct(el, translated) {
    var old = dirs.get(el), want = rtl ? 'rtl' : 'ltr';
    if (translated && getComputedStyle(el).direction !== want) el.setAttribute('dir', want);
    else if (!translated) { if (old === null) el.removeAttribute('dir'); else el.setAttribute('dir', old); }
  }

  /* ---- sayfa değiştikçe ---- */

  var dirty = new Set(), timer = 0;
  function watch(root) {
    if (root.__wbWatched) return;
    root.__wbWatched = true;
    mo.observe(root, { childList: true, characterData: true, subtree: true });
  }
  var mo = new MutationObserver(function (list) {
    list.forEach(function (m) {
      if (m.type === 'characterData') { if (fresh(m.target)) dirty.add(m.target); }
      else m.addedNodes.forEach(function (n) { if (n.nodeType === 1 || (n.nodeType === 3 && fresh(n))) dirty.add(n); });
    });
    if (dirty.size && !timer) timer = setTimeout(rescan, 120);
  });

  function rescan() {
    timer = 0;
    var all = Array.from(dirty); dirty.clear();
    if (state.size > 4000) state.forEach(function (v, n) { if (!n.isConnected) state.delete(n); });
    all.forEach(function (n) {
      if (!n.isConnected) return;
      for (var p = n.parentNode; p; p = p.parentNode) if (all.length < 200 && all.indexOf(p) >= 0) return;
      scan(n);
    });
    greet(); pump();
  }

  /** Sayfanın dilini anlamak için en uzun paragraflar gönderilir (menüler yanıltmasın). */
  function greet() {
    if (greeted) return;
    var texts = [];
    groupsOf.forEach(function (list) { list.forEach(function (g) { texts.push(g.nodes.map(raw).join('').replace(/\s+/g, ' ').trim()); }); });
    queue.forEach(function (g) { texts.push(g.nodes.map(raw).join('').replace(/\s+/g, ' ').trim()); });
    if (!texts.length) state.forEach(function (s) { if (texts.length < 400) texts.push(s.src.trim()); });
    texts.sort(function (a, b) { return b.length - a.length; });
    var sample = texts.slice(0, 5).map(function (s) { return s.slice(0, 400); }).join('\n');
    if (sample.length < 24 && document.readyState !== 'complete') return;
    if (!LETTER.test(sample)) return;
    greeted = true;
    post({ t: 'hello', lang: document.documentElement.lang || '', sample: sample });
  }

  window.__wordbee = {
    start: function (d, lang, right) {
      if (d !== doc) return;
      if (used && used !== lang) { used = lang; window.__wordbee.restart(); return; }
      target = used = lang; rtl = right; on = true; pump();
    },
    done: function (d, id, res) {
      if (d !== doc || !flying[id]) return;
      var batch = flying[id];
      delete flying[id]; count--;
      if (res) batch.forEach(function (g) { try { apply(g, res); } catch (e) {} });
      pump();
    },
    show: function (translated) {
      shown = translated;
      state.forEach(function (s, n) { if (s.out !== null && n.nodeValue === (translated ? s.src : s.out)) n.nodeValue = translated ? s.out : s.src; });
      dirs.forEach(function (v, el) { direct(el, translated); });
      pump();
    },
    restart: function () {
      state.forEach(function (s, n) { if (s.out !== null && n.nodeValue === s.out) n.nodeValue = s.src; });
      dirs.forEach(function (v, el) { direct(el, false); });
      state.clear(); groupsOf.forEach(function (v, el) { io.unobserve(el); }); groupsOf.clear(); dirs.clear();
      queue = []; flying = {}; count = 0; on = false; greeted = false; doc = Math.random().toString(36).slice(2);
      scan(document.body); greet();
    }
  };

  function begin() {
    if (!document.body) { setTimeout(begin, 30); return; }
    watch(document.documentElement);
    scan(document.body);
    greet();
    addEventListener('load', function () { greet(); });
    // Geri dönünce sayfa bellekten açılırsa uygulama yeniden haberdar edilir
    addEventListener('pageshow', function (e) {
      if (!e.persisted) return;
      Object.keys(flying).forEach(function (id) { queue = queue.concat(flying[id]); });
      flying = {}; count = 0; on = false; greeted = false;
      setTimeout(greet, 300);
    });
  }
  begin();
})();
"""
}
