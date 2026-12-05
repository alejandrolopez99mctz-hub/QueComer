const { readFileSync } = require('node:fs');
const { runInNewContext } = require('node:vm');
const { test } = require('node:test');
const assert = require('node:assert/strict');
const code = readFileSync(__dirname + '/Code.gs', 'utf8');

function servicio(responses) {
  const calls = [];
  const context = {
    console: { error() {} },
    ScriptApp: { getOAuthToken: () => 'owner-test-token' },
    ContentService: {
      MimeType: { JSON: 'application/json' },
      createTextOutput: text => ({ setMimeType: () => JSON.parse(text) })
    },
    UrlFetchApp: { fetch(url, options) {
      calls.push({ url, options });
      const response = responses.shift();
      assert.ok(response, 'Llamada inesperada');
      return { getResponseCode: () => response.status || 200,
        getContentText: () => JSON.stringify(response.body) };
    } }
  };
  runInNewContext(code, context);
  const login = data => context.doPost({ postData: { contents: JSON.stringify(data) } });
  return { login, calls };
}
const request = { code: 'authorization-code', codeVerifier: 'a'.repeat(43), uid: 'attacker-id' };
const token = { access_token: 'x-test-token', token_type: 'bearer', scope: 'tweet.read users.read' };

test('no consulta servicios ni firma sin código y PKCE válidos', () => {
  const s = servicio([]);
  assert.equal(s.login({ uid: 'victim' }).error, 'solicitud_invalida');
  assert.equal(s.login({ code: 'x', codeVerifier: 'short' }).error, 'solicitud_invalida');
  assert.equal(s.calls.length, 0);
});
test('un código rechazado por X nunca genera sesión de Firebase', () => {
  const s = servicio([{ status: 401, body: {} }]);
  assert.equal(s.login(request).error, 'acceso_no_disponible');
  assert.equal(s.calls.length, 1);
});
test('usa el cliente y retorno del servidor y el ID verificado por X', () => {
  const s = servicio([{ body: token }, { body: { data: { id: '123', name: 'Isai' } } },
    { body: { signedJwt: 'firebase-test-token' } }, { body: {} }]);
  const result = s.login(request);
  assert.equal(result.firebaseToken, 'firebase-test-token');
  const payload = JSON.parse(JSON.parse(s.calls[2].options.payload).payload);
  assert.equal(payload.uid, 'x:123');
  assert.equal(payload.claims.login_provider, 'x');
  assert.equal(payload.exp - payload.iat, 3600);
  assert.equal(s.calls[0].options.payload.redirect_uri, 'com.example.recetario://oauth/x');
  assert.equal(s.calls[3].url, 'https://api.x.com/2/oauth2/revoke');
});
test('no firma un perfil con ID inválido y revoca el token obtenido', () => {
  const s = servicio([{ body: token }, { body: { data: { id: '../victim', name: 'x' } } }, { body: {} }]);
  assert.equal(s.login(request).error, 'acceso_no_disponible');
  assert.equal(s.calls.length, 3);
  assert.ok(!s.calls.some(call => call.url.includes('signJwt')));
});
test('no convierte un fallo de firma en acceso exitoso', () => {
  const s = servicio([{ body: token }, { body: { data: { id: '123', name: 'Isai' } } },
    { status: 403, body: {} }, { body: {} }]);
  assert.equal(s.login(request).etapa, 'firma_firebase');
  assert.equal(s.calls.length, 4);
});
