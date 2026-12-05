# Twitter y modo oscuro en QueComer

Se conserva Google y el acceso local existente. El único proveedor social añadido es Twitter / X.
La implementación mantiene Activities, XML, FirebaseAuth y SQLite, como la maqueta de música:
https://github.com/EduNihil-Glitch/Music_App_JoseCorona (referencia revisada: fcd96c9).

## Conexión OAuth 2.0: actualización del 5 de diciembre de 2026

La aplicación nueva de X **33710412**, en la cuenta de desarrollador QueComer,
ya tiene configurado un cliente **nativo público** con retorno
`com.example.recetario://oauth/x`. Google sigue habilitado en Firebase.

X deshabilitó OAuth 1.0a para aplicaciones nuevas desde el 1 de diciembre de 2026.
Por eso esta cuenta nueva no puede usar el proveedor integrado `twitter.com` de
Firebase como la maqueta. La conexión se adaptó a OAuth 2.0 con PKCE S256 y
autenticación personalizada de Firebase. El usuario autorizó esa adaptación.

Flujo implementado:

1. `TwitterOAuth.kt` genera un estado y un verificador aleatorios. El navegador
   recibe únicamente el reto SHA-256, el identificador público y los permisos
   `tweet.read users.read`. No se solicita correo, publicación, mensajes ni acceso sin conexión.
2. Android recibe el código, valida el estado y la vigencia de diez minutos,
   y consume la solicitud una sola vez. Las preferencias temporales quedan
   excluidas de las copias de seguridad y transferencias entre dispositivos.
3. `TwitterLoginViewModel.kt` envía el código y el verificador por HTTPS al servicio.
   La operación se conserva durante la recreación de la Activity.
4. `servicio-x/Code.gs`, ejecutado en Google Apps Script como el propietario,
   canjea el código con el cliente y retorno configurados en el servidor.
   Consulta exclusivamente `/2/users/me` para obtener el ID real de X.
5. La API IAM Credentials firma un token personalizado de Firebase con UID
   `x:<id de X>`. No se confía en un ID enviado por Android. El token de X se
   revoca después de usarlo y no se persiste.
6. Android llama a `signInWithCustomToken`, actualiza el nombre recibido del servicio
   y abre el inicio cuando Firebase confirma el acceso. Perfil cierra esta sesión
   con el `signOut()` existente. No se fusionan cuentas por nombre ni correo.

### Estado de la publicación

El usuario decidió mantener **Spark sin facturación**. No se publican Cloud Functions.
Se creó y vinculó este proyecto de Apps Script a QueComer:
https://script.google.com/home/projects/11bgeYZoqg7rN2UqvcjAhI4DiBvgFBtqcdWmpFoT49w7sf_pc2cWmImsX/edit

La identidad `quecomer-x-auth@quecomer-f7977.iam.gserviceaccount.com` está creada
sin claves descargadas. El propietario tiene el rol Creador de tokens únicamente
sobre esa identidad. La API IAM Service Account Credentials está habilitada.
El manifiesto de Apps Script solicita únicamente `script.external_request` e `iam`.

**Pendiente:** Google mostró la advertencia «Google hasn’t verified this app»
durante la autorización del propietario. El usuario debe revisarla y decidir si
autoriza. La implementación aún no ha entregado una URL `/exec` utilizable.
Después se debe registrar esa URL en `twitter_servicio_url`, activar
`twitter_servicio_activo`, reconstruir el APK y completar un acceso real con X.
El botón informa de la activación pendiente mientras la bandera está desactivada.
No se presenta esta integración como un inicio de sesión real ya aprobado.

La consola nativa de Twitter en Firebase permanece deshabilitada porque depende
del flujo antiguo. El usuario de X se autenticará en Firebase con el proveedor
personalizado (`custom`), identificado también por el claim `login_provider: x`.

Documentación oficial:

- X OAuth 2.0 y PKCE: https://docs.x.com/fundamentals/authentication/oauth-2-0/authorization-code
- Firebase tokens personalizados: https://firebase.google.com/docs/auth/admin/create-custom-tokens
- Apps Script web apps: https://developers.google.com/apps-script/guides/web
- Firma IAM sin archivos de claves: https://docs.cloud.google.com/iam/docs/reference/credentials/rest/v1/projects.serviceAccounts/signJwt

## Modo oscuro automático

Se usa el sensor `TYPE_LIGHT` únicamente en `HomeActivity`:

- Menos de 10 lux: modo oscuro.
- Más de 20 lux: modo claro.
- Entre ambos límites: conserva la apariencia actual para evitar parpadeos.
- Sin sensor: conserva la apariencia del sistema e informa al usuario.

Se usa `delegate.localNightMode`, por lo que el cambio por sensor solo se aplica al inicio.
Al cambiar de apariencia o girar el teléfono se conserva el país seleccionado.
El sensor se registra en `onResume` y se libera en `onPause`.

Para una prueba manual, abre el inicio de recetas y cubre el sensor del teléfono; después ilumínalo.
En Android Emulator, usa Extended controls > Virtual sensors > Additional sensors > Light.

Con el emulador Captura abierto, ejecuta `./verificar-sensor.ps1` en PowerShell. El script instala la app y sus pruebas, envía 5 y 50 lux al sensor virtual y comprueba:

- Que se aplique la apariencia correspondiente.
- Que Italia siga seleccionada después de recrear la pantalla.
- Que Perfil no herede el modo forzado del inicio.

Guarda las capturas en `evidencias/inicio_oscuro.png` y `evidencias/inicio_claro.png`.
La prueba `SensorLuzTest` se omite en la suite normal porque requiere controlar el sensor desde el host; el script la ejecuta de forma explícita.

Documentación del sensor: https://developer.android.com/develop/sensors-and-location/sensors/sensors_environment

## Archivos para explicar el código

- `MainActivity.kt`: acceso Google existente, botón X y recepción del retorno del navegador.
- `TwitterOAuth.kt`: estado, PKCE, caducidad y validación del retorno.
- `TwitterLoginViewModel.kt`: canje por HTTPS y acceso con token personalizado de Firebase.
- `servicio-x/Code.gs`: servicio de identificación con X y firma de Firebase.
- `activity_main.xml`: botón Twitter junto al acceso Google.
- `HomeActivity.kt`: sensor de luz, cambio local de apariencia y conservación del país.
- `res/values/colores_inicio.xml` y `res/values-night/colores_inicio.xml`: colores de inicio para ambas apariencias.
- `DatabaseHelper.kt`, `FavoritesActivity.kt`, `DetailsActivity.kt` y `Notificaciones.kt`: funciones existentes de favoritos y notificaciones.

Antes de los cambios se creó un respaldo de código en `D:\Memoria xd\QueComer-respaldo-20261204-085232.zip`.

## Verificación del 4 de diciembre de 2026

- `assembleDebug`: correcto. APK generado en `app/build/outputs/apk/debug/app-debug.apk`.
- `testDebugUnitTest`: 5 pruebas, sin fallos.
- `lintDebug`: sin errores; el informe registra 99 advertencias, incluidas cadenas fijas y atributos de versiones posteriores al SDK mínimo.
- Pruebas específicas del sensor: correctas con 5 y 50 lux, con capturas revisadas visualmente.
- `connectedDebugAndroidTest`: correcto usando el certificado de pruebas HTTPS ya existente en el equipo:

  `./gradlew.bat connectedDebugAndroidTest -Pandroid.testInstrumentationRunnerArguments.testCa=/data/local/tmp/quecomer-test-ca.cer`

La ejecución inicial sin ese certificado no pudo completar la prueba de TheMealDB.
El certificado se usa exclusivamente en el proceso de instrumentación mediante el mecanismo que el proyecto ya incluía. No se modificaron los certificados ni el cliente de red del APK.
La prueba real de Google o Twitter con cuentas del equipo no forma parte de estas verificaciones.

## Revisión de OAuth 2.0 del 5 de diciembre de 2026

- `assembleDebug`, `testDebugUnitTest` y `assembleDebugAndroidTest`: correctos.
- `TwitterOAuthTest` ejecutado en Android Emulator: 2 pruebas correctas. Comprueba
  PKCE S256, estado aleatorio, retorno de un solo uso y rechazo de destinos ajenos.
- `node --test servicio-x/Code.test.cjs`: 5 comprobaciones de seguridad correctas
  (datos incompletos, código rechazado, ID obtenido de X, perfil inválido y fallo de firma).
  Usan respuestas controladas para comprobar el rechazo de errores; no son evidencia
  de autenticación real ni sustituyen el acceso pendiente con una cuenta.
