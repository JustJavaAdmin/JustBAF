(() => {
  'use strict';
  const path = location.pathname;
  document.querySelectorAll('nav a[href]').forEach(link => {
    const route = new URL(link.href, location.href).pathname;
    if (path === route || (route !== '/' && path.startsWith(route + '/'))) link.setAttribute('aria-current', 'page');
  });
  const error = document.querySelector('[role="alert"]');
  if (error && error.textContent.trim()) {
    error.tabIndex = -1;error.id ||= 'form-errors';
    const message=error.textContent.trim();const links=document.createElement('ul');
    document.querySelectorAll('label[for]').forEach(label=>{
      const name=(label.querySelector('span')?.textContent||label.firstChild?.textContent||'').trim();
      const control=document.getElementById(label.htmlFor);
      if(name&&control&&(message.startsWith(name+':')||message.startsWith(name+' is required'))){control.setAttribute('aria-invalid','true');control.setAttribute('aria-describedby',error.id);const li=document.createElement('li'),link=document.createElement('a');link.href='#'+control.id;link.textContent='Review '+name;li.append(link);links.append(li);}
    });if(links.children.length)error.append(links);error.focus();
  }
  document.addEventListener('invalid', event => event.target.setAttribute('aria-invalid', 'true'), true);
  document.addEventListener('input', event => {
    if (event.target.validity?.valid) event.target.removeAttribute('aria-invalid');
  });
  document.querySelectorAll('form[method="post"]').forEach(form => {
    form.addEventListener('submit', event => {
      if (form.dataset.busy === 'true') { event.preventDefault(); return; }
      form.dataset.busy = 'true'; form.setAttribute('aria-busy', 'true');
      const status = document.createElement('p'); status.setAttribute('role', 'status');
      status.className = 'submission-status'; status.textContent = 'Submitting. Please wait for confirmation…';
      form.appendChild(status);
      // Preserve successful submitter values before changing button state.
      setTimeout(() => form.querySelectorAll('[type="submit"]').forEach(button => { button.disabled = true; }), 0);
    });
  });
  addEventListener('pageshow', () => document.querySelectorAll('form[data-busy]').forEach(form => {
    delete form.dataset.busy; form.removeAttribute('aria-busy');
    form.querySelectorAll('[type="submit"]').forEach(button => { button.disabled = false; });
    form.querySelectorAll('.submission-status').forEach(status => status.remove());
  }));
})();
