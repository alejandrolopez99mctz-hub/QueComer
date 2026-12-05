// QueComer: OAuth 2.0 de X -> token personalizado de Firebase.
// Se ejecuta en Apps Script como el propietario; no contiene claves privadas.
const X_CLIENT_ID = 'b3RLOWp1R1lrb3RlOHVGTmlHT3Y6MTpjaQ';
const X_REDIRECT = 'com.example.recetario://oauth/x';
const FIREBASE_SIGNER = 'quecomer-x-auth@quecomer-f7977.iam.gserviceaccount.com';

function doGet() {
  return respuesta_({ servicio: 'QueComer: acceso con X', metodo: 'POST' });
}

function doPost(e) {
  let token;
  let etapa = 'solicitud';
  try {
    const contenido = e && e.postData && e.postData.contents;
    if (!contenido || contenido.length > 8192) return respuesta_({ error: 'solicitud_invalida' });
    const datos = JSON.parse(contenido);
    if (typeof datos.code !== 'string' || !datos.code || datos.code.length > 4096 ||
        /\s/.test(datos.code) || typeof datos.codeVerifier !== 'string' ||
        !/^[A-Za-z0-9._~-]{43,128}$/.test(datos.codeVerifier)) {
      return respuesta_({ error: 'solicitud_invalida' });
    }
    etapa = 'autorizacion_x';
    const credencial = consultar_('https://api.x.com/2/oauth2/token', {
      method: 'post', payload: {
        grant_type: 'authorization_code', client_id: X_CLIENT_ID,
        redirect_uri: X_REDIRECT, code: datos.code, code_verifier: datos.codeVerifier
      }
    });
    token = credencial.access_token;
    if (!token || String(credencial.token_type).toLowerCase() !== 'bearer' ||
        !String(credencial.scope).split(' ').includes('users.read')) throw new Error('token');
    etapa = 'perfil_x';
    const usuario = consultar_('https://api.x.com/2/users/me', {
      headers: { Authorization: 'Bearer ' + token }
    }).data;
    if (!usuario || typeof usuario.id !== 'string' || !/^\d{1,25}$/.test(usuario.id) ||
        typeof usuario.name !== 'string') throw new Error('perfil');
    etapa = 'firma_firebase';
    const ahora = Math.floor(Date.now() / 1000);
    const contenidoJwt = {
      iss: FIREBASE_SIGNER, sub: FIREBASE_SIGNER,
      aud: 'https://identitytoolkit.googleapis.com/google.identity.identitytoolkit.v1.IdentityToolkit',
      iat: ahora, exp: ahora + 3600, uid: 'x:' + usuario.id,
      claims: { login_provider: 'x' }
    };
    const firmado = consultar_('https://iamcredentials.googleapis.com/v1/projects/-/serviceAccounts/' +
      encodeURIComponent(FIREBASE_SIGNER) + ':signJwt', {
        method: 'post', contentType: 'application/json',
        headers: { Authorization: 'Bearer ' + ScriptApp.getOAuthToken() },
        payload: JSON.stringify({ payload: JSON.stringify(contenidoJwt) })
      });
    if (!firmado.signedJwt) throw new Error('firma');
    return respuesta_({ firebaseToken: firmado.signedJwt, displayName: usuario.name.slice(0, 100) });
  } catch (_) {
    // Registrar solo la etapa, nunca códigos, credenciales ni respuestas privadas.
    console.error('QueComer: fallo en ' + etapa);
    return respuesta_({ error: 'acceso_no_disponible', etapa: etapa });
  } finally {
    if (token) {
      try {
        consultar_('https://api.x.com/2/oauth2/revoke', {
          method: 'post', payload: { token: token, client_id: X_CLIENT_ID }
        });
      } catch (_) { /* No guardamos el token; también tiene caducidad en X. */ }
    }
  }
}

function consultar_(url, opciones) {
  const salida = UrlFetchApp.fetch(url, Object.assign({
    muteHttpExceptions: true, followRedirects: false
  }, opciones || {}));
  if (salida.getResponseCode() < 200 || salida.getResponseCode() >= 300) throw new Error('servicio');
  return JSON.parse(salida.getContentText());
}

function respuesta_(datos) {
  return ContentService.createTextOutput(JSON.stringify(datos))
    .setMimeType(ContentService.MimeType.JSON);
}
