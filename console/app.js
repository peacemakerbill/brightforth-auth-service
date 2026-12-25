/* Generated from the controllers of this service: every endpoint, with its access rule and a sample request. */
const ENDPOINTS = [{"m":"GET","p":"/api/v1/auth/activate","g":"Activate","d":"","a":"public","b":null,"q":[["token",false,""]],"f":[]},{"m":"POST","p":"/api/v1/auth/activate","g":"Activate","d":"The page confirms with format=json and stays where it is.","a":"public","b":null,"q":[["token",false,""],["format",true,""]],"f":[]},{"m":"POST","p":"/api/v1/auth/activation/resend","g":"Activation","d":"","a":"public","b":{"email":"user@example.com"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/audit","g":"Admin audit","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/kyc","g":"Admin kyc","d":"","a":"COMPLIANCE or ADMIN","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/admin/kyc/{id}/decision","g":"Admin kyc","d":"","a":"COMPLIANCE or ADMIN","b":{"approve":false},"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/kyc/{userId}/files/{kind}","g":"Admin kyc","d":"","a":"COMPLIANCE or ADMIN","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/admin/privacy/run","g":"Admin privacy","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/settings","g":"Admin settings","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"DELETE","p":"/api/v1/admin/settings/{key}","g":"Admin settings","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/settings/{key}","g":"Admin settings","d":"","a":"ADMIN","b":{"value":"string"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/social","g":"Admin social","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/sponsors","g":"Admin sponsors","d":"","a":"COMPLIANCE or ADMIN","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/admin/sponsors/{id}/decision","g":"Admin sponsors","d":"","a":"COMPLIANCE or ADMIN","b":{"approve":false},"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/stats","g":"Admin stats","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/storage-settings","g":"Admin storage settings","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"DELETE","p":"/api/v1/admin/storage-settings/attachments","g":"Admin storage settings","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/storage-settings/attachments","g":"Admin storage settings","d":"","a":"ADMIN","b":{},"q":[],"f":[]},{"m":"POST","p":"/api/v1/admin/storage-settings/attachments/check","g":"Admin storage settings","d":"Tries the settings without saving them.","a":"ADMIN","b":{},"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/storage-settings/browse","g":"Admin storage settings","d":"The folders inside path.","a":"ADMIN","b":null,"q":[["path",true,""]],"f":[]},{"m":"POST","p":"/api/v1/admin/storage-settings/folders","g":"Admin storage settings","d":"Makes a folder from the picker and returns it, ready to open.","a":"ADMIN","b":{},"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/users","g":"Admin users","d":"","a":"ADMIN","b":null,"q":[["q",true,""],["role",true,""],["status",true,""],["page",true,"0"],["size",true,"25"]],"f":[]},{"m":"POST","p":"/api/v1/admin/users","g":"Admin users","d":"","a":"ADMIN","b":{"firstName":"Jane","lastName":"Wanjiru","email":"user@example.com","phone":"254712345678","country":"KE","role":"string","password":"ChangeMe-1234"},"q":[],"f":[]},{"m":"DELETE","p":"/api/v1/admin/users/{id}","g":"Admin users","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/admin/users/{id}","g":"Admin users","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/users/{id}","g":"Admin users","d":"","a":"ADMIN","b":{"firstName":"Jane","middleName":"string","lastName":"Wanjiru","email":"user@example.com","phone":"254712345678","country":"KE","address1":"Moi Avenue","address2":"Moi Avenue","city":"Nairobi","region":"string","postalCode":"string","dateOfBirth":"1995-04-12"},"q":[],"f":[]},{"m":"DELETE","p":"/api/v1/admin/users/{id}/2fa","g":"Admin users","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/admin/users/{id}/logout","g":"Admin users","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/users/{id}/otp-channel","g":"Admin users","d":"","a":"ADMIN","b":{"channel":"string"},"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/users/{id}/password","g":"Admin users","d":"","a":"ADMIN","b":{"password":"ChangeMe-1234"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/admin/users/{id}/password-reset","g":"Admin users","d":"","a":"ADMIN","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/users/{id}/role","g":"Admin users","d":"","a":"ADMIN","b":{"role":"string"},"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/users/{id}/status","g":"Admin users","d":"","a":"ADMIN","b":{"status":"string","reason":"Hello from Postman","days":1},"q":[],"f":[]},{"m":"PUT","p":"/api/v1/admin/users/{id}/verification","g":"Admin users","d":"","a":"ADMIN","b":{"kycStatus":"string","sponsorStatus":"string"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/directory/follows/{id}","g":"Directory","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/directory/me","g":"Directory","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/directory/me/followers","g":"Directory","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/directory/me/following","g":"Directory","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/directory/search","g":"Directory","d":"","a":"signed in","b":null,"q":[["query",false,""]],"f":[]},{"m":"GET","p":"/api/v1/directory/users","g":"Directory","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/directory/users/{id}","g":"Directory","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/health","g":"Health","d":"","a":"public","b":null,"q":[],"f":[]},{"m":"GET","p":"/internal/erasures","g":"Internal","d":"","a":"internal","b":null,"q":[],"f":[]},{"m":"POST","p":"/internal/notifications/email","g":"Internal","d":"","a":"internal","b":{"userId":"{{userId}}","subject":"Example","title":"Example","message":"Hello from Postman"},"q":[],"f":[]},{"m":"POST","p":"/internal/people/nearby","g":"Internal","d":"","a":"internal","b":{"viewerId":"{{viewerId}}","exclude":["string"],"limit":0,"offset":1},"q":[],"f":[]},{"m":"GET","p":"/internal/revocations","g":"Internal","d":"","a":"internal","b":null,"q":[],"f":[]},{"m":"GET","p":"/internal/users/by-roles","g":"Internal","d":"For the wallet's staff clean-up: everyone who holds one of these roles.","a":"internal","b":null,"q":[["roles",false,""]],"f":[]},{"m":"GET","p":"/internal/users/validate-email/{email}","g":"Internal","d":"For the wallet, before it accepts a paybill payment: whether this email belongs to a live, verified account.","a":"internal","b":null,"q":[],"f":[]},{"m":"GET","p":"/internal/users/{email}/details","g":"Internal","d":"For the wallet, which is keyed by email: a person's name parts and state.","a":"internal","b":null,"q":[],"f":[]},{"m":"GET","p":"/internal/users/{id}","g":"Internal","d":"","a":"internal","b":null,"q":[],"f":[]},{"m":"GET","p":"/internal/users/{id}/contact","g":"Internal","d":"For the wallet only: who owns a wallet, so a customer can pay the paybill with their phone number as the account number.","a":"internal","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/kyc","g":"Kyc","d":"","a":"signed in","b":{"idType":"string","idNumber":"string","country":"KE","documentUrl":"https://example.com","selfieUrl":"https://example.com"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/kyc/documents","g":"Kyc","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/kyc-files/{id}","g":"Kyc files","d":"","a":"public","b":null,"q":[["exp",false,""],["sig",false,""]],"f":[]},{"m":"POST","p":"/api/v1/auth/login","g":"Login","d":"","a":"public","b":{"email":"user@example.com","password":"ChangeMe-1234","code":"123456","method":"string"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/login/prompt","g":"Login","d":"Polled by the sign-in screen while it waits for the owner to enter the number.","a":"public","b":{"id":"{{id}}","secret":"ChangeMe-1234"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/logout","g":"Logout","d":"","a":"public","b":{"refreshToken":"token"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/me","g":"Me","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/auth/me","g":"Me","d":"","a":"signed in","b":{"firstName":"Jane","middleName":"string","lastName":"Wanjiru","phone":"254712345678","country":"KE","address1":"Moi Avenue","address2":"Moi Avenue","city":"Nairobi","region":"string","postalCode":"string","dateOfBirth":"1995-04-12"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/passkey/login","g":"Passkey","d":"","a":"public","b":{"id":"{{id}}","authenticatorData":"string","clientDataJSON":"string","signature":"string"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/passkey/options","g":"Passkey","d":"","a":"public","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/password/change","g":"Password","d":"","a":"signed in","b":{"currentPassword":"ChangeMe-1234","newPassword":"ChangeMe-1234"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/password/forgot","g":"Password","d":"","a":"public","b":{"email":"user@example.com","channel":"string"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/password/reset","g":"Password","d":"","a":"public","b":{"email":"user@example.com","code":"123456","newPassword":"ChangeMe-1234"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/people/{id}","g":"People","d":"What anyone signed in may see of one person: the username, and each part they have not hidden.","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/places/details","g":"Places","d":"","a":"public","b":null,"q":[["id",false,""],["session",true,""]],"f":[]},{"m":"GET","p":"/api/v1/places/search","g":"Places","d":"","a":"public","b":null,"q":[["q",false,""],["country",true,""],["session",true,""]],"f":[]},{"m":"DELETE","p":"/api/v1/privacy/deletion","g":"Privacy","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/privacy/deletion","g":"Privacy","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/privacy/export","g":"Privacy","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/refresh","g":"Refresh","d":"","a":"public","b":{"refreshToken":"token"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/register","g":"Register","d":"","a":"public","b":{"firstName":"Jane","middleName":"string","lastName":"Wanjiru","email":"user@example.com","phone":"254712345678","password":"ChangeMe-1234","country":"KE","address1":"Moi Avenue","address2":"Moi Avenue","city":"Nairobi","region":"string","postalCode":"string","dateOfBirth":"1995-04-12"},"q":[],"f":[]},{"m":"PUT","p":"/api/v1/auth/security","g":"Security","d":"","a":"signed in","b":{"otpChannel":"string","loginCode":false},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/2fa/disable","g":"Security","d":"","a":"signed in","b":{"code":"123456"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/2fa/enable","g":"Security","d":"","a":"signed in","b":{"code":"123456"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/2fa/setup","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/security/activity","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/confirm","g":"Security","d":"","a":"signed in","b":{"password":"ChangeMe-1234","code":"123456"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/email/confirm","g":"Security","d":"","a":"signed in","b":{"newEmail":"string","code":"123456"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/email/start","g":"Security","d":"","a":"signed in","b":{"newEmail":"string","code":"123456"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/security/passkeys","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/passkeys","g":"Security","d":"","a":"signed in","b":{"id":"{{id}}","publicKey":"string","clientDataJSON":"string","name":"Jane Wanjiru"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/passkeys/options","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"DELETE","p":"/api/v1/auth/security/passkeys/{id}","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/security/prompts","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/prompts/{id}","g":"Security","d":"","a":"signed in","b":{"number":1,"deny":false},"q":[],"f":[]},{"m":"PUT","p":"/api/v1/auth/security/push","g":"Security","d":"","a":"signed in","b":{"token":"token"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/security/sessions","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"DELETE","p":"/api/v1/auth/security/sessions/{id}","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/verify/{what}/confirm","g":"Security","d":"","a":"signed in","b":{"code":"123456"},"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/security/verify/{what}/send","g":"Security","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"POST","p":"/api/v1/auth/social/finish","g":"Social","d":"","a":"public","b":{"verifier":"{{verifier}}","ticket":"{{ticket}}"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/social/providers","g":"Social","d":"","a":"public","b":null,"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/social/{provider}/start","g":"Social","d":"","a":"public","b":null,"q":[["challenge",false,""],["returnTo",true,""]],"f":[]},{"m":"POST","p":"/api/v1/sponsor-applications","g":"Sponsor applications","d":"","a":"signed in","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/auth/username","g":"Username","d":"","a":"signed in","b":{"username":"jane"},"q":[],"f":[]},{"m":"GET","p":"/api/v1/auth/username/check","g":"Username","d":"Is this name allowed and free?","a":"signed in","b":null,"q":[["name",true,""]],"f":[]},{"m":"GET","p":"/api/v1/auth/visibility","g":"Visibility","d":"Which parts of my profile other people can see.","a":"signed in","b":null,"q":[],"f":[]},{"m":"PUT","p":"/api/v1/auth/visibility","g":"Visibility","d":"Switch parts on or off.","a":"signed in","b":{},"q":[],"f":[]}];
const details = (u = {}) => [
  {name: 'firstName', label: 'First name', value: u.firstName}, {name: 'middleName', label: 'Middle name (optional)', value: u.middleName},
  {name: 'lastName', label: 'Last name', value: u.lastName}, {name: 'dateOfBirth', label: 'Date of birth (optional)', type: 'date', value: u.dateOfBirth},
  {name: 'phone', label: 'Phone', hint: '254712345678', value: u.phone}, {name: 'country', label: 'Country code', value: u.country || 'KE'},
  {name: 'address1', label: 'Address line 1', value: u.address1}, {name: 'address2', label: 'Address line 2 (optional)', value: u.address2},
  {name: 'city', label: 'City or town', value: u.city}, {name: 'region', label: 'County, state or province', value: u.region},
  {name: 'postalCode', label: 'Postal code (optional)', value: u.postalCode}];
const MUST = new Set(['firstName', 'lastName', 'dateOfBirth', 'phone', 'country', 'address1', 'city']);
window.signedOutExtras = start => [form('Create an account', [...details().map(f => MUST.has(f.name) ? {...f, required: true, label: f.label.replace(' (optional)', '')} : f),
  {name: 'email', label: 'Email', type: 'email', required: true}, {name: 'password', label: 'Password (10+ characters)', type: 'password', required: true}], 'Register', async v => {
    const r = await api('auth', 'POST', '/api/v1/auth/register', Object.fromEntries(Object.entries(v).filter(([, x]) => x !== '')));
    adopt(r);
    if (r.user?.activationRequired) toast('Check your email for the activation link');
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
    form('My details', details(store.user), 'Save changes', async v => { await confirmed(async h => { store.user = await api('auth', 'PUT', '/api/v1/auth/me', v, h); }); toast('Saved'); })},
  {title: 'Verify identity', sub: 'Submit a document for admin review.', render: () =>
    form('KYC', [{name: 'idType', label: 'Document', options: ['NATIONAL_ID', 'PASSPORT', 'DRIVING_LICENCE']}, {name: 'idNumber', label: 'Document number'},
      {name: 'country', label: 'Country code', value: store.user.country || 'KE'}, {name: 'document', label: 'Document (JPG, PNG or PDF)', type: 'file'}, {name: 'selfie', label: 'Selfie', type: 'file'}],
      'Submit for review', async v => {
        const up = async f => { if (!f || !f.size) throw new Error('Choose both files'); await freshToken(); const r = await fetch(url('auth', '/api/v1/kyc/documents'), {method: 'POST', headers: {Authorization: 'Bearer ' + store.token, 'Content-Type': 'application/octet-stream'}, body: f}); const d = await r.json(); if (!r.ok) throw new Error(d.message || 'Upload failed'); return d.ref; };
        v = {idType: v.idType, idNumber: v.idNumber, country: v.country, documentUrl: await up(v.document), selfieUrl: await up(v.selfie)}; await api('auth', 'POST', '/api/v1/kyc', v); toast('Submitted'); show(0); })},
  {title: 'Become a sponsor', sub: 'Needs a verified identity.', render: () =>
    h('div', {class: 'card'}, h('p', {}, 'Current status: ' + store.user.sponsorStatus), btn('Apply', async () => { await api('auth', 'POST', '/api/v1/sponsor-applications', {}); toast('Application sent'); }))},
  {title: 'Change password', sub: 'Signs out your other devices.', render: () =>
    form('Password', [{name: 'currentPassword', label: 'Current password', type: 'password'}, {name: 'newPassword', label: 'New password (10+ characters)', type: 'password'}],
      'Change password', async v => { adopt(await api('auth', 'POST', '/api/v1/auth/password/change', v)); toast('Password changed'); })},
  {title: 'Security', sub: 'Verification, one-time codes and two-factor.', render: () => {
    const base = '/api/v1/auth/security';
    const done = async () => { toast('Done'); store.token = null; const r = await api('auth', 'POST', '/api/v1/auth/refresh', {refreshToken: store.refresh}); adopt(r); refresh(); };
    const verify = what => async () => { await api('auth', 'POST', `${base}/verify/${what}/send`, {}); const code = await askOne('Verify your ' + what, 'Code', {text: 'We sent a code to your ' + what + '.'}); if (!code) return; await api('auth', 'POST', `${base}/verify/${what}/confirm`, {code}); await done(); };
    const u = store.user;
    return [h('div', {class: 'card'}, h('h3', {}, 'Verification'), h('p', {}, `Email: ${u.emailVerified ? 'verified' : 'not verified'}   Phone: ${u.phoneVerified ? 'verified' : 'not verified'}`), h('div', {class: 'row'}, btn('Verify email', verify('email')), btn('Verify phone', verify('phone')))),
      h('div', {class: 'card'}, h('h3', {}, 'One-time codes'), h('div', {class: 'row'}, btn('Send by email', async () => { await api('auth', 'PUT', base, {otpChannel: 'EMAIL'}); await done(); }), btn('Send by SMS', async () => { await api('auth', 'PUT', base, {otpChannel: 'SMS'}); await done(); }),
        btn(u.loginCode ? 'Stop asking for a code at sign-in' : 'Ask for a code at sign-in', async () => { await confirmed(x => api('auth', 'PUT', base, {loginCode: !u.loginCode}, x)); await done(); }))),
      h('div', {class: 'card'}, h('h3', {}, 'Authenticator app: ' + (u.totpEnabled ? 'on' : 'off')), h('div', {class: 'row'}, u.totpEnabled
        ? btn('Turn off', async () => { const code = await askOne('Turn off two-factor', 'Code from your app, or a backup code', {ok: 'Turn off'}); if (!code) return; await api('auth', 'POST', base + '/2fa/disable', {code}); await done(); }, 'red')
        : btn('Turn on', async () => { const s = await api('auth', 'POST', base + '/2fa/setup', {}); const v = await dialog('Turn on two-factor', {text: 'Add this setup key to your authenticator app, then type the 6-digit code it shows.', pre: s.secret, ok: 'Turn on', fields: [{name: 'code', label: '6-digit code'}]});
            const code = v && v.code.trim(); if (!code) return;
            const r = await api('auth', 'POST', base + '/2fa/enable', {code}); await dialog('Backup codes', {text: 'Save these now. Each one works once.', pre: r.backupCodes.join('\n'), ok: 'I have saved them', cancel: null}); await done(); })))];
  }},
  {title: 'My devices', sub: 'Where you are signed in.', render: async () => {
    const rows = await api('auth', 'GET', '/api/v1/auth/security/sessions');
    if (!rows.length) return empty('No open sessions.');
    return rows.map(s => h('div', {class: 'card'}, h('h3', {}, s.device), h('p', {class: 'muted'}, s.ip), h('div', {class: 'row'}, btn('Sign out', async () => { await api('auth', 'DELETE', '/api/v1/auth/security/sessions/' + s.id); refresh(); }, 'red'))));
  }},
  {title: 'Passkeys', sub: 'Sign in with your fingerprint, face or device PIN.', render: async () => {
    const base = '/api/v1/auth/security/passkeys';
    const rows = await api('auth', 'GET', base);
    return [...rows.map(k => h('div', {class: 'card'}, h('h3', {}, k.name), h('div', {class: 'row'}, btn('Remove', async () => { await api('auth', 'DELETE', base + '/' + k.id); refresh(); }, 'red')))),
      btn('Add a passkey', async () => {
        const o = await api('auth', 'POST', base + '/options', {});
        const c = await navigator.credentials.create({publicKey: {challenge: b64dec(o.challenge), rp: {name: 'Brightforth', id: o.rpId},
          user: {id: new TextEncoder().encode(o.userId), name: store.user.email, displayName: store.user.name},
          pubKeyCredParams: [{type: 'public-key', alg: -7}], authenticatorSelection: {residentKey: 'required', userVerification: 'required'}, attestation: 'none'}});
        await api('auth', 'POST', base, {id: b64enc(c.rawId), publicKey: b64enc(c.response.getPublicKey()), clientDataJSON: b64enc(c.response.clientDataJSON), name: 'Passkey added ' + new Date().toLocaleDateString()});
        toast('Passkey added'); refresh();
      })];
  }},
  {title: 'My data', sub: 'Export your data or delete your account.', render: () => h('div', {class: 'card'},
    h('p', {}, store.user.deleteAt ? 'Deletion is scheduled for ' + store.user.deleteAt : 'Financial and verified identity records are kept for as long as the law requires.'),
    h('div', {class: 'row'}, btn('Download my data', async () => {
      const all = {};
      for (const s of Object.keys(PORTS)) all[s] = await api(s, 'GET', '/api/v1/privacy/export');
      const a = h('a', {href: URL.createObjectURL(new Blob([JSON.stringify(all, null, 2)], {type: 'application/json'})), download: 'brightforth-my-data.json'}); a.click();
    }), store.user.deleteAt
      ? btn('Keep my account', async () => { await api('auth', 'DELETE', '/api/v1/privacy/deletion'); store.user.deleteAt = null; refresh(); })
      : btn('Delete my account', async () => { await confirmed(x => api('auth', 'POST', '/api/v1/privacy/deletion', {}, x)); store.user = await api('auth', 'GET', '/api/v1/auth/me'); refresh(); }, 'red')))},
  {title: 'Users', admin: true, sub: 'Search, create and manage accounts.', render: () => {
    const out = h('div', {});
    const act = fn => async () => { await fn(); toast('Done'); await load(); };
    const q = h('input', {placeholder: 'Name, email, phone or username'});
    async function load() {
      const r = await api('auth', 'GET', '/api/v1/admin/users?q=' + encodeURIComponent(q.value));
      out.replaceChildren(h('p', {class: 'muted'}, `${r.total} accounts`), ...r.items.map(u => {
        const base = '/api/v1/admin/users/' + u.id;
        const role = h('select', {}, ['USER', 'SPONSOR', 'MODERATOR', 'COMPLIANCE', 'FINANCE', 'ADMIN'].map(x => h('option', {value: x}, x)));
        role.value = u.role;
        role.addEventListener('change', () => attempt(act(() => api('auth', 'PUT', base + '/role', {role: role.value}))));
        const st = (label, status) => btn(label, act(async () => {
          const reason = status === 'ACTIVE' ? '' : await askOne(label + ' ' + u.name, 'Reason (shown to the user)', {ok: label});
          if (reason === null) throw new Error('Cancelled');
          await api('auth', 'PUT', base + '/status', {status, reason});
        }), status === 'ACTIVE' ? '' : 'red');
        return h('div', {class: 'card'}, h('h3', {}, `${u.name}  [${u.status}]`), h('p', {class: 'text muted'}, `${u.email}\n${u.phone}\nIdentity: ${u.kycStatus}   Sponsor: ${u.sponsorStatus}`),
          h('div', {class: 'row'}, role, u.status === 'ACTIVE' ? [st('Suspend', 'SUSPENDED'), st('Ban', 'BANNED'), st('Deactivate', 'DEACTIVATED'), st('Archive', 'ARCHIVED')] : st('Activate', 'ACTIVE'),
            btn('Send reset code', act(() => api('auth', 'POST', base + '/password-reset', {}))), btn('Sign out everywhere', act(() => api('auth', 'POST', base + '/logout', {})))));
      }));
    }
    attempt(load);
    return [h('div', {class: 'row'}, q, btn('Search', load)), out,
      form('Create an account', [{name: 'firstName', label: 'First name'}, {name: 'lastName', label: 'Last name'}, {name: 'email', label: 'Email', type: 'email'}, {name: 'phone', label: 'Phone'}, {name: 'country', label: 'Country code', value: 'KE'},
        {name: 'role', label: 'Role', options: ['USER', 'SPONSOR', 'MODERATOR', 'COMPLIANCE', 'FINANCE', 'ADMIN']}, {name: 'password', label: 'Password (leave empty to email a code)', type: 'password'}], 'Create', async v => {
        await api('auth', 'POST', '/api/v1/admin/users', v); toast('Created'); await load(); })];
  }},
  {title: 'Social sign-in', admin: true, sub: 'Which providers are ready, and the address to register with each one.', render: async () => {
    const rows = await api('auth', 'GET', '/api/v1/admin/social');
    return rows.map(s => {
      const state = !(s.clientIdSet && s.secretSet) ? 'Needs keys' : s.enabled ? 'Ready' : 'Switched off in Settings';
      const key = 'SOCIAL_' + s.provider.toUpperCase() + '_';
      const secret = s.provider === 'apple' ? key + 'PRIVATE_KEY' : key + 'CLIENT_SECRET';
      return h('div', {class: 'card'}, h('h3', {}, (SOCIAL_NAMES[s.provider] || s.provider) + '  '), h('span', {class: 'pill'}, state),
        h('p', {class: 'muted'}, 'Register this callback address with the provider:'), h('p', {class: 'text'}, s.callbackUrl),
        h('p', {class: 'muted'}, `${key}CLIENT_ID is ${s.clientIdSet ? 'set' : 'missing'}. ${secret} is ${s.secretSet ? 'set' : 'missing'}.`));
    });
  }},
  {title: 'Settings', admin: true, sub: 'Changes apply immediately.', render: async () => {
    const rows = await api('auth', 'GET', '/api/v1/admin/settings');
    return rows.map(s => {
      let input;
      if (s.type === 'boolean') input = h('select', {}, ['On', 'Off'].map(x => h('option', {value: x}, x)));
      else if (s.type === 'choice') input = h('select', {}, s.options.map(x => h('option', {value: x}, x)));
      else input = h('input', {type: s.type === 'number' ? 'number' : 'text'});
      input.value = s.type === 'boolean' ? (s.value ? 'On' : 'Off') : s.value;
      const value = () => s.type === 'boolean' ? input.value === 'On' : s.type === 'number' ? parseInt(input.value, 10) : input.value;
      return h('div', {class: 'card'}, h('h3', {}, s.label), h('p', {class: 'muted'}, s.key), h('div', {class: 'row'}, input,
        btn('Save', async () => { await api('auth', 'PUT', '/api/v1/admin/settings/' + s.key, {value: value()}); toast('Saved'); }),
        btn('Default', async () => { await api('auth', 'DELETE', '/api/v1/admin/settings/' + s.key); refresh(); }, 'alt')));
    });
  }},
  {title: 'Audit log', admin: true, sub: 'Who did what, newest first.', render: async () => {
    const rows = await api('auth', 'GET', '/api/v1/admin/audit');
    if (!rows.length) return empty('Nothing recorded yet.');
    return rows.map(a => h('div', {class: 'card'}, h('h3', {}, a.action), h('p', {class: 'text muted'}, `${a.at}\nBy: ${a.actor}\nOn: ${a.target}\nFrom: ${a.ip}`)));
  }},
  {title: 'KYC queue', admin: true, roles: ['COMPLIANCE'], sub: 'Identity checks waiting for a decision.', render: async () => {
    const rows = await api('auth', 'GET', '/api/v1/admin/kyc');
    if (!rows.length) return empty('Nothing waiting.');
    return rows.map(u => h('div', {class: 'card'}, h('h3', {}, `${u.name}  (${u.idType})`), h('p', {class: 'text muted'}, u.email),
      h('div', {class: 'row'}, ...['document', 'selfie'].map(k => btn('View ' + k, async () => { const r = await api('auth', 'GET', `/api/v1/admin/kyc/${u.id}/files/${k}`); window.open(r.url.startsWith('/') ? url('auth', r.url) : r.url, '_blank', 'noopener'); }, 'alt')), ...[true, false].map(ok => btn(ok ? 'Approve' : 'Reject', async () => { await api('auth', 'POST', `/api/v1/admin/kyc/${u.id}/decision`, {approve: ok}); refresh(); }, ok ? '' : 'red')))));
  }},
  {title: 'Sponsor decisions', admin: true, roles: ['COMPLIANCE'], sub: 'Approve or reject a sponsor application by user ID.', render: () =>
    form('Decision', [{name: 'id', label: 'User ID'}, {name: 'decision', label: 'Decision', options: ['Approve', 'Reject']}], 'Submit', async v => {
      await api('auth', 'POST', `/api/v1/admin/sponsors/${encodeURIComponent(v.id)}/decision`, {approve: v.decision === 'Approve'}); toast('Done'); })},
  {title: 'Storage', admin: true, sub: 'Where this service keeps its files. A folder on this machine, or a NAS that is mounted on it.', render: () => storagePanel('auth', '/api/v1/admin/storage-settings')},
  {title: 'People', sub: 'Find someone by name, username or the start of their email address. Emails that people hide are never shown.', render: () => {
    const out = h('div', {});
    return [form('Search', [{name: 'query', label: 'Name, username or email'}], 'Search', async v => {
      const rows = await api('auth', 'GET', '/api/v1/directory/search?query=' + encodeURIComponent(v.query.trim()));
      out.replaceChildren(...(rows.length ? rows.map(p => h('div', {class: 'card person'}, avatarEl({name: p.name || p.displayName || p.username, profilePictureUrl: p.profilePictureUrl}, 44),
        h('div', {}, h('b', {}, p.name || p.displayName || p.username), h('div', {class: 'muted'}, ['@' + (p.username || ''), p.email].filter(Boolean).join('  |  '))))) : [empty('Nobody found.')]));
    }), out];
  }},
  explorerTab('auth', ENDPOINTS),
]);
