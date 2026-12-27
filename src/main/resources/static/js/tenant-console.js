(() => {
  'use strict';
  const root = document.querySelector('[data-tenant-console]');
  if (!root) return;

  // Every section remains available as a normal in-page link if JavaScript is unavailable.
  const panels = Array.from(root.querySelectorAll('.tc-panel'));
  const links = Array.from(root.querySelectorAll('.tenant-tabs a'));
  const flash = root.querySelector('.tc-feedback');
  function showSection(moveFocus) {
    const hash = location.hash.slice(1);
    if (hash === 'main' && panels.some(panel => panel.hidden)) return;
    const current = panels.find(panel => panel.id === hash)
      || panels.find(panel => panel.id === root.dataset.start) || panels[0];
    if (!current) return;
    panels.forEach(panel => { panel.hidden = panel !== current; });
    const selected = current.id === 'new-invitation' ? 'invite' : current.id;
    links.forEach(link => {
      if (link.hash === '#' + selected) link.setAttribute('aria-current', 'location');
      else link.removeAttribute('aria-current');
    });
    if (moveFocus) {
      if (flash) flash.hidden = true;
      const heading = current.querySelector('h2');
      if (heading) {
        heading.tabIndex = -1;
        heading.focus({ preventScroll: true });
      }
      root.querySelector('.tenant-tabs').scrollIntoView({ block: 'start' });
    } else if (flash) {
      flash.focus({ preventScroll: true });
      requestAnimationFrame(() => flash.scrollIntoView({ block: 'nearest' }));
    }
  }
  showSection(false);
  window.addEventListener('hashchange', () => showSection(true));
  window.addEventListener('pageshow', event => { if (event.persisted) showSection(false); });

  const bundle = root.querySelector('#invite-bundle');
  const admin = root.querySelector('#invite-admin');
  const hint = root.querySelector('#invite-guidance');
  const submit = root.querySelector('#invite-submit');
  if (!bundle || !admin || !hint || !submit) return;
  const roles = {
    REQUESTER: 'Requesters can start service requests.',
    READER: 'Readers can view service configuration.',
    AUTHOR: 'Authors can view and edit service configuration.',
    TESTER: 'Testers can review configuration and run release tests.',
    RELEASE_APPROVER: 'Release approvers can review and approve releases.',
    PUBLISHER: 'Publishers can publish approved releases.',
    AUTHORITY_MANAGER: 'Authority managers can manage delegated authority.',
    AUDITOR: 'Auditors can review audit records.'
  };
  function describeRole() {
    const approval = admin.checked || !['REQUESTER', 'READER'].includes(bundle.value);
    const next = approval
      ? 'Another administrator must approve this invitation before account setup.'
      : 'Account setup can start without a second approval.';
    hint.textContent = [roles[bundle.value], next,
      admin.checked ? 'Administrators also need multi-factor authentication.' : '']
      .filter(Boolean).join(' ');
    submit.textContent = approval ? 'Request approval' : 'Send invitation';
  }
  bundle.addEventListener('change', describeRole);
  admin.addEventListener('change', describeRole);
  window.addEventListener('pageshow', describeRole);
  describeRole();
})();
