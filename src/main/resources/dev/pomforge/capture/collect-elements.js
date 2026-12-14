// Collects interactive and landmark elements from the document, including open shadow roots.
// Runs inside the page. Returns plain objects so Playwright can serialise them.
() => {
  const INTERACTIVE = 'a[href],button,input:not([type=hidden]),select,textarea,summary,[role],[contenteditable=""],[contenteditable=true],[onclick],[tabindex]:not([tabindex="-1"]),h1,h2,h3,label,iframe';
  const KEEP_ATTRS = ['id','name','type','class','data-testid','data-test','data-test-id','data-qa','data-cy','aria-label','aria-labelledby','placeholder','title','href','alt','for','role','value','aria-expanded','aria-controls','aria-haspopup','src'];
  const out = [];
  const seen = new Set();

  const implicitRole = (el) => {
    const explicit = el.getAttribute('role');
    if (explicit) return explicit.split(' ')[0];
    const tag = el.tagName.toLowerCase();
    const type = (el.getAttribute('type') || '').toLowerCase();
    switch (tag) {
      case 'a': return el.hasAttribute('href') ? 'link' : null;
      case 'button': return 'button';
      case 'summary': return 'button';
      case 'select': return el.multiple || (el.size && el.size > 1) ? 'listbox' : 'combobox';
      case 'textarea': return 'textbox';
      case 'h1': case 'h2': case 'h3': case 'h4': case 'h5': case 'h6': return 'heading';
      case 'img': return el.getAttribute('alt') === '' ? 'presentation' : 'img';
      case 'iframe': return null;
      case 'label': return null;
      case 'input':
        if (['button','submit','reset','image'].includes(type)) return 'button';
        if (type === 'checkbox') return 'checkbox';
        if (type === 'radio') return 'radio';
        if (type === 'range') return 'slider';
        if (type === 'number') return 'spinbutton';
        if (type === 'search') return el.hasAttribute('list') ? 'combobox' : 'searchbox';
        if (['email','tel','text','url',''].includes(type)) return el.hasAttribute('list') ? 'combobox' : 'textbox';
        if (type === 'password') return null; // Playwright exposes password inputs without a textbox role
        return null;
    }
    return null;
  };

  const textOf = (el) => (el.innerText || el.textContent || '').replace(/\s+/g, ' ').trim();

  const labelText = (el) => {
    const root = el.getRootNode();
    const byIds = (ids) => ids.split(/\s+/).map(id => {
      const n = root.getElementById ? root.getElementById(id) : document.getElementById(id);
      return n ? textOf(n) : '';
    }).join(' ').trim();
    if (el.getAttribute('aria-labelledby')) {
      const t = byIds(el.getAttribute('aria-labelledby'));
      if (t) return t;
    }
    if (el.getAttribute('aria-label')) return el.getAttribute('aria-label').trim();
    if (el.id && root.querySelector) {
      try {
        const lab = root.querySelector('label[for="' + CSS.escape(el.id) + '"]');
        if (lab) return textOf(lab);
      } catch (e) {}
    }
    const wrap = el.closest && el.closest('label');
    if (wrap) return textOf(wrap);
    return '';
  };

  const accessibleName = (el, role) => {
    const tag = el.tagName.toLowerCase();
    const type = (el.getAttribute('type') || '').toLowerCase();
    const lab = labelText(el);
    if (lab) return lab;
    if (tag === 'input' && ['submit','button','reset'].includes(type)) return el.value || (type === 'submit' ? 'Submit' : '');
    if (tag === 'input' && type === 'image') return el.getAttribute('alt') || '';
    if (tag === 'img') return el.getAttribute('alt') || '';
    if (['button','link','tab','menuitem','heading','option','checkbox','radio','switch','treeitem','cell','columnheader'].includes(role) || ['button','a','summary'].includes(tag)) {
      const t = textOf(el);
      if (t) return t.slice(0, 120);
      const img = el.querySelector && el.querySelector('img[alt]');
      if (img) return img.getAttribute('alt');
    }
    if (el.getAttribute('title')) return el.getAttribute('title');
    if (el.getAttribute('placeholder') && ['textbox','searchbox','combobox','spinbutton'].includes(role)) return el.getAttribute('placeholder');
    return '';
  };

  const cssPath = (el) => {
    const parts = [];
    let node = el;
    while (node && node.nodeType === 1) {
      let part = node.tagName.toLowerCase();
      const parent = node.parentElement;
      if (parent) {
        const same = Array.from(parent.children).filter(c => c.tagName === node.tagName);
        if (same.length > 1) part += ':nth-of-type(' + (same.indexOf(node) + 1) + ')';
      }
      parts.unshift(part);
      node = parent;
    }
    return parts.join(' > ');
  };

  const xpath = (el) => {
    const parts = [];
    let node = el;
    while (node && node.nodeType === 1) {
      let idx = 1;
      let sib = node.previousElementSibling;
      while (sib) { if (sib.tagName === node.tagName) idx++; sib = sib.previousElementSibling; }
      parts.unshift(node.tagName.toLowerCase() + '[' + idx + ']');
      node = node.parentElement;
    }
    return '/' + parts.join('/');
  };

  const isVisible = (el) => {
    const r = el.getBoundingClientRect();
    if (r.width === 0 || r.height === 0) return false;
    const s = getComputedStyle(el);
    return s.visibility !== 'hidden' && s.display !== 'none' && parseFloat(s.opacity || '1') > 0;
  };

  const sectionOf = (el) => {
    const sec = el.closest && el.closest('header,nav,footer,main,aside,form,section,[role=dialog],[role=navigation],table');
    if (!sec) return '';
    const tag = sec.tagName.toLowerCase();
    const role = sec.getAttribute('role');
    const label = sec.getAttribute('aria-label') || sec.id || '';
    return (role || tag) + (label ? ':' + label : '');
  };

  const visit = (root, shadowHost) => {
    const nodes = root.querySelectorAll('*');
    for (const el of nodes) {
      if (el.shadowRoot) visit(el.shadowRoot, el);
      if (!el.matches(INTERACTIVE)) continue;
      if (seen.has(el)) continue;
      seen.add(el);
      const tag = el.tagName.toLowerCase();
      const role = implicitRole(el);
      if (tag === 'label' && el.getAttribute('for')) continue; // labels are used for names, not modelled
      if (role === 'presentation' || role === 'none' || role === 'generic') continue;
      const attrs = {};
      for (const a of KEEP_ATTRS) {
        if (el.hasAttribute(a)) attrs[a] = String(el.getAttribute(a)).slice(0, 200);
      }
      const r = el.getBoundingClientRect();
      out.push({
        tag,
        role: role || '',
        name: accessibleName(el, role || '').replace(/\s+/g, ' ').trim().slice(0, 120),
        text: textOf(el).slice(0, 120),
        labelText: labelText(el).slice(0, 120),
        attrs,
        x: Math.round(r.left + window.scrollX), y: Math.round(r.top + window.scrollY),
        width: Math.round(r.width), height: Math.round(r.height),
        visible: isVisible(el),
        inShadow: !!shadowHost,
        shadowHostTag: shadowHost ? shadowHost.tagName.toLowerCase() : '',
        cssPath: shadowHost ? '' : cssPath(el),
        xpath: shadowHost ? '' : xpath(el),
        section: sectionOf(el)
      });
    }
  };
  visit(document, null);
  return out;
}
