(() => {
  'use strict';
  const root = document.documentElement;
  root.classList.add('enhanced');
  const sidebar = document.querySelector('#app-navigation');
  const toggle = document.querySelector('#open-menu');
  const collapse = document.querySelector('#collapse-sidebar');
  const profile = document.querySelector('.profile-menu');
  const main = document.querySelector('main');

  if (sidebar && toggle && collapse) {
    const mobile = matchMedia('(max-width: 900px)');
    const overlay = document.querySelector('.nav-backdrop');
    const close = sidebar.querySelector('[data-menu-close]');
    const links = [...sidebar.querySelectorAll('nav a')];
    const current = links.filter(link => {
      const route = new URL(link.href).pathname;
      return location.pathname === route || location.pathname.startsWith(route + '/');
    }).sort((a,b) => b.pathname.length - a.pathname.length)[0];
    if (current) current.setAttribute('aria-current', 'page');

    function setDrawer(open, restore = false) {
      root.classList.toggle('nav-open', open);
      sidebar.inert = mobile.matches && !open;
      if (main) main.inert = open;
      document.querySelector('.app-topbar').inert = open;
      overlay.hidden = !open;
      toggle.setAttribute('aria-expanded', String(open));
      if (open) close.focus();
      else if (restore) toggle.focus();
    }
    function compact(active) {
      root.classList.toggle('compact', active);
      collapse.setAttribute('aria-expanded', String(!active));
      collapse.title = active ? 'Expand menu' : 'Collapse menu';
      collapse.querySelector('span').textContent = collapse.title;
    }
    try { compact(localStorage.getItem('justbaf.compact') === 'true'); } catch { compact(false); }
    collapse.addEventListener('click', () => {
      const active = !root.classList.contains('compact');
      compact(active);
      try { localStorage.setItem('justbaf.compact', String(active)); } catch { /* Optional preference. */ }
    });
    setDrawer(false);
    mobile.addEventListener('change', () => setDrawer(false));
    toggle.addEventListener('click', () => setDrawer(true));
    document.querySelectorAll('[data-menu-close]').forEach(control => {
      control.addEventListener('click', () => setDrawer(false, true));
    });
    document.addEventListener('keydown', event => {
      if (!root.classList.contains('nav-open')) return;
      if (event.key === 'Escape') setDrawer(false, true);
      if (event.key === 'Tab') {
        const first = sidebar.querySelector('a'), last = links.at(-1);
        if (event.shiftKey && document.activeElement === first) { event.preventDefault(); last.focus(); }
        else if (!event.shiftKey && document.activeElement === last) { event.preventDefault(); first.focus(); }
      }
    });
    window.addEventListener('pageshow', () => setDrawer(false));
  }

  if (profile) {
    document.addEventListener('click', event => { if (!profile.contains(event.target)) profile.open = false; });
    document.addEventListener('keydown', event => {
      if (event.key === 'Escape' && profile.open) {
        profile.open = false;
        profile.querySelector('summary').focus();
      }
    });
  }

  const dateFormat = new Intl.DateTimeFormat('en-GB', {
    day:'numeric', month:'short', year:'numeric', hour:'2-digit', minute:'2-digit', timeZoneName:'short'
  });
  document.querySelectorAll('time').forEach(el => {
    const iso = el.getAttribute('datetime') || el.textContent.trim();
    if (!/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}/.test(iso)) return;
    const date = new Date(iso);
    if (Number.isNaN(date.valueOf())) return;
    el.dateTime = iso;
    el.title = iso;
    el.textContent = dateFormat.format(date);
  });

  const error = document.querySelector('[role="alert"]:not([hidden])');
  if (error && error.textContent.trim()) {
    error.tabIndex = -1;
    error.id ||= 'form-errors';
    const message = error.textContent.trim();
    const links = document.createElement('ul');
    document.querySelectorAll('label[for]').forEach(label => {
      const name = (label.querySelector('span')?.textContent || label.firstChild?.textContent || '').trim();
      const control = document.getElementById(label.htmlFor);
      if (name && control && (message.startsWith(name + ':') || message.startsWith(name + ' is required'))) {
        control.setAttribute('aria-invalid','true');
        control.setAttribute('aria-describedby', error.id);
        const li = document.createElement('li'), link = document.createElement('a');
        link.href = '#' + control.id;
        link.textContent = 'Review ' + name;
        li.append(link);
        links.append(li);
      }
    });
    if (links.children.length) error.append(links);
    error.focus();
  }
  document.addEventListener('invalid', event => event.target.setAttribute('aria-invalid', 'true'), true);
  document.addEventListener('input', event => {
    if (event.target.validity?.valid) event.target.removeAttribute('aria-invalid');
  });

  // Re-submit through native validation with the original button and command key.
  const dialog = document.querySelector('#action-confirmation');
  const approved = new WeakSet();
  function confirmAction(form, button) {
    const title = button.textContent.trim().replace(/\s+/g,' ');
    const target = button.closest('article, tr')?.querySelector('h2,h3,h4,th,[data-record-name]')?.textContent.trim();
    const message = button.dataset.confirm || (target ? 'This change affects ' + target + '. ' : '') +
      'Check your selection and reason before continuing.';
    if (!dialog?.showModal) return window.confirm(title + '?\n' + message);
    dialog.querySelector('h2').textContent = title + '?';
    dialog.querySelector('p').textContent = message;
    dialog.querySelector('[value="confirm"]').textContent = title;
    dialog.returnValue = '';
    dialog.addEventListener('close', () => {
      if (dialog.returnValue !== 'confirm') { button.focus(); return; }
      approved.add(button);
      try { form.requestSubmit(button); } finally { approved.delete(button); }
    }, {once:true});
    dialog.showModal();
    return false;
  }
  document.addEventListener('submit', event => {
    const form = event.target, button = event.submitter;
    if (event.defaultPrevented || form.method !== 'post') return;
    if (form.dataset.busy === 'true') { event.preventDefault(); return; }
    if (button?.matches('.button-danger,[data-confirm]') && !approved.has(button) && !confirmAction(form,button)) {
      event.preventDefault();
      return;
    }
    form.dataset.busy = 'true';
    form.setAttribute('aria-busy', 'true');
    const status = document.createElement('p');
    status.setAttribute('role','status');
    status.className = 'submission-status';
    status.textContent = 'Submitting. Please wait…';
    form.append(status);
    setTimeout(() => {
      if (event.defaultPrevented) { resetForm(form); return; }
      form.querySelectorAll('[type="submit"]:not(:disabled)').forEach(b => {
        b.dataset.submitting = 'true'; b.disabled = true;
      });
    }, 0);
  });
  function resetForm(form) {
    delete form.dataset.busy;
    form.removeAttribute('aria-busy');
    form.querySelectorAll('[data-submitting]').forEach(b => { delete b.dataset.submitting; b.disabled = false; });
    form.querySelector('.submission-status')?.remove();
  }
  window.addEventListener('pageshow', () => document.querySelectorAll('form[data-busy]').forEach(resetForm));
})();
