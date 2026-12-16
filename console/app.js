const details = (u = {}) => [
  {name: 'firstName', label: 'First name', value: u.firstName}, {name: 'middleName', label: 'Middle name (optional)', value: u.middleName},
  {name: 'lastName', label: 'Last name', value: u.lastName}, {name: 'dateOfBirth', label: 'Date of birth (optional)', type: 'date', value: u.dateOfBirth},
  {name: 'phone', label: 'Phone', hint: '254712345678', value: u.phone}, {name: 'country', label: 'Country code', value: u.country || 'KE'},
  {name: 'address1', label: 'Address line 1', value: u.address1}, {name: 'address2', label: 'Address line 2 (optional)', value: u.address2},
  {name: 'city', label: 'City or town', value: u.city}, {name: 'region', label: 'County, state or province', value: u.region},
  {name: 'postalCode', label: 'Postal code (optional)', value: u.postalCode}];
window.signedOutExtras = start => [form('Create an account', [...details(), {name: 'email', label: 'Email', type: 'email'},
  {name: 'password', label: 'Password (10+ characters)', type: 'password'}], 'Register', async v => {
    adopt(await api('auth', 'POST', '/api/v1/auth/register', v));
    start();
  })];
boot('auth', [
  {title: 'Profile', sub: 'Who you are on Brightforth.', render: async () => {
    const u = store.user = await api('auth', 'GET', '/api/v1/auth/me');
    return h('div', {},
      h('div', {class: 'balance'}, h('b', {}, u.name), u.username ? '@' + u.username : ''),
      h('div', {class: 'card'}, h('h3', {}, 'Details'), [['Email', u.email], ['Phone', u.phone], ['Country', u.country], ['Address', [u.address1, u.address2].filter(Boolean).join(', ')],
        ['City', u.city], ['Region', u.region], ['Postal code', u.postalCode], ['Date of birth', u.dateOfBirth], ['Identity', u.kycStatus], ['Sponsor', u.sponsorStatus], ['User ID', u.id]]
        .map(([k, x]) => h('p', {}, h('span', {class: 'muted'}, k + ': '), x || 'Not added yet'))));
  }},
  {title: 'Edit details', sub: 'Name and date of birth lock once KYC is submitted.', render: () =>
    form('My details', details(store.user), 'Save changes', async v => { store.user = await api('auth', 'PUT', '/api/v1/auth/me', v); toast('Saved'); })},
  {title: 'Verify identity', sub: 'Submit a document for admin review.', render: () =>
    form('KYC', [{name: 'idType', label: 'Document', options: ['NATIONAL_ID', 'PASSPORT', 'DRIVING_LICENCE']}, {name: 'idNumber', label: 'Document number'},
      {name: 'country', label: 'Country code', value: store.user.country || 'KE'}, {name: 'documentUrl', label: 'Document photo link'}, {name: 'selfieUrl', label: 'Selfie link'}],
      'Submit for review', async v => { await api('auth', 'POST', '/api/v1/kyc', v); toast('Submitted'); show(0); })},
  {title: 'Become a sponsor', sub: 'Needs a verified identity.', render: () =>
    h('div', {class: 'card'}, h('p', {}, 'Current status: ' + store.user.sponsorStatus), btn('Apply', async () => { await api('auth', 'POST', '/api/v1/sponsor-applications', {}); toast('Application sent'); }))},
  {title: 'Change password', sub: 'Signs out your other devices.', render: () =>
    form('Password', [{name: 'currentPassword', label: 'Current password', type: 'password'}, {name: 'newPassword', label: 'New password (10+ characters)', type: 'password'}],
      'Change password', async v => { adopt(await api('auth', 'POST', '/api/v1/auth/password/change', v)); toast('Password changed'); })},
  {title: 'Audit log', admin: true, sub: 'Who did what, newest first.', render: async () => {
    const rows = await api('auth', 'GET', '/api/v1/admin/audit');
    if (!rows.length) return empty('Nothing recorded yet.');
    return rows.map(a => h('div', {class: 'card'}, h('h3', {}, a.action), h('p', {class: 'text muted'}, `${a.at}\nBy: ${a.actor}\nOn: ${a.target}\nFrom: ${a.ip}`)));
  }},
  {title: 'KYC queue', admin: true, sub: 'Identity checks waiting for a decision.', render: async () => {
    const rows = await api('auth', 'GET', '/api/v1/admin/kyc');
    if (!rows.length) return empty('Nothing waiting.');
    return rows.map(u => h('div', {class: 'card'}, h('h3', {}, `${u.name}  (${u.idType})`), h('p', {class: 'text muted'}, `${u.email}\nDocument: ${u.documentUrl}\nSelfie: ${u.selfieUrl}`),
      h('div', {class: 'row'}, ...[true, false].map(ok => btn(ok ? 'Approve' : 'Reject', async () => { await api('auth', 'POST', `/api/v1/admin/kyc/${u.id}/decision`, {approve: ok}); refresh(); }, ok ? '' : 'red')))));
  }},
  {title: 'Sponsor decisions', admin: true, sub: 'Approve or reject a sponsor application by user ID.', render: () =>
    form('Decision', [{name: 'id', label: 'User ID'}, {name: 'decision', label: 'Decision', options: ['Approve', 'Reject']}], 'Submit', async v => {
      await api('auth', 'POST', `/api/v1/admin/sponsors/${encodeURIComponent(v.id)}/decision`, {approve: v.decision === 'Approve'}); toast('Done'); })},
]);
