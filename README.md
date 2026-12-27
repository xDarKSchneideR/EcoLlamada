# EcoLlamada

Aplicación Android para grabar llamadas telefónicas automáticamente y guardarlas
como archivos de audio **solo en tu móvil**, con el nombre y el número de quien
llama, organización por año/mes, renombrado, notas, favoritas, búsqueda,
reproductor, exportación y compartir con otras apps.

- **Sin dependencias externas**: Java puro y APIs del propio Android.
  Ni AndroidX, ni Kotlin, ni librerías de terceros. El APK pesa unos 69 KB.
- **Sin permiso de internet**: nada puede salir del móvil salvo que tú
  compartas o exportes un archivo.
- **Permisos mínimos**: micrófono, estado del teléfono, registro de llamadas
  y notificaciones. No pide contactos, almacenamiento, ubicación, SMS ni cámara.
- Android 12 o superior (pensada y ajustada para un Galaxy Note20 Ultra).
- **Temas**: oscuro dorado (gris casi negro y letras doradas), claro suave
  (fondo arena, sin blanco cegador) o seguir el sistema. Los interruptores
  muestran también «Activado»/«Desactivado» para que el estado se vea sin dudar.
- **Gratuita**: contacto en Dashgamingx@gmail.com y donación voluntaria por
  PayPal en https://paypal.me/DarkSchneideR, sin desbloquear funciones.

## La verdad técnica (léela antes de juzgarla)

Android reserva el audio interno de la llamada —ambas voces en digital— a las
apps del sistema. La fuente `VOICE_CALL`/`VOICE_DOWNLINK` exige el permiso
`CAPTURE_AUDIO_OUTPUT`, reservado a componentes del sistema y **imposible de
obtener para cualquier app instalable**, ni esta ni las de la tienda. Por eso la
mayoría de grabadoras solo captan tu voz o silencio: Android silencia el
micrófono de las apps normales durante una llamada.

EcoLlamada usa la vía que la política de audio de Android deja a la
accesibilidad: un servicio de accesibilidad activado (que **no lee la pantalla**,
`canRetrieveWindowContent=false`) + proceso en primer plano + captura
`VOICE_RECOGNITION`. Así el micrófono no se silencia durante la llamada.

Lo que eso significa en la práctica:

| Situación | Tu voz | Voz del interlocutor |
|---|---|---|
| Altavoz / manos libres | Clara | Buena |
| Auricular pegado a la oreja | Clara | Débil, pero la nivelación automática la sube |
| Auriculares Bluetooth o de cable | Clara | Casi nula (su voz no llega al micrófono) |

La app incluye **nivelación automática de volumen** (suave/normal/fuerte) para
igualar ambas voces y un limitador para que la tuya no sature. También detecta
si Android silenció parte de la captura y te lo marca en la grabación.

Si tu Samsung ofrece grabación nativa en **Teléfono → ⋮ → Ajustes → Grabar
llamadas**, úsala: es la única vía digital perfecta, porque la hace el propio
sistema. En muchos Galaxy europeos esa opción viene oculta por región; por eso
existe EcoLlamada.

## Instalación en el móvil

1. Descarga [`EcoLlamada-1.1.2.apk`](https://github.com/xDarKSchneideR/EcoLlamada/releases/latest/download/EcoLlamada-1.1.2.apk) desde la última Release de este repositorio
   y ábrelo en el móvil. Android pedirá permitir instalar desde esa fuente: acéptalo.
2. Abre EcoLlamada y sigue la tarjeta de puesta en marcha:
   - **1 · Conceder permisos** (micrófono, teléfono, registro de llamadas,
     notificaciones).
   - **2 · Permitir ajustes restringidos**: como la app viene de fuera de la
     tienda, Android bloquea la accesibilidad hasta que vayas a
     *Ajustes → Aplicaciones → EcoLlamada → ⋮ → Permitir ajustes restringidos*
     y confirmes con PIN/huella.
   - **3 · Activar accesibilidad EcoLlamada** en
     *Ajustes → Accesibilidad → Aplicaciones instaladas*.
3. En Samsung, protege la app de la batería:
   *Ajustes → Batería → Límites de uso en segundo plano →
   Aplicaciones que nunca se suspenden → EcoLlamada*.
4. Haz una **llamada de prueba** de unos 20 segundos hablando ambas personas.
   Al colgar, la grabación aparecerá en la lista con nombre, número y duración.

## Uso

- **Automático**: al descolgar empieza a grabar (notificación visible con botón
  Detener) y al colgar guarda el archivo. Puedes limitarlo a entrantes o
  salientes, descartar grabaciones muy cortas y, si quieres, que active el
  altavoz automáticamente para que la otra voz se oiga mejor (desactivado por
  defecto, porque cambia cómo suena la llamada).
- **Nombre automático**: `2026-12-26_15-30-00_Entrante_María_600123123.m4a`,
  organizado en carpetas por año y mes dentro del espacio privado de la app.
  El nombre sale del registro de llamadas (sin pedir permiso de contactos).
- **Toca una grabación** para reproducirla (con avance/retroceso de 10 s y
  velocidad 1×–2×), renombrarla (también se renombra el archivo), ponerle una
  nota, marcarla favorita, compartirla con otra app o exportarla donde quieras.
- **Buscar y filtrar** por nombre, número o nota; favoritas, entrantes,
  salientes, manuales o con notas; ordenar por fecha, nombre, duración o tamaño.
- **Grabación manual** para pruebas o notas de voz, e **importar audio** de
  otras apps a la misma biblioteca.
- **Exportar todas en ZIP** con un `indice.csv` (fecha, contacto, número,
  duración, nota…) desde Ajustes.
- **Retención opcional**: borrar automáticamente a los 30/90/180/365 días.
  Las favoritas nunca se borran solas. Por defecto se conserva todo.
- **Calidad**: AAC-LC en M4A a 24/32/48/64 kbps (48 kbps ≈ 21 MB/hora).
- **Apariencia**: en Ajustes puedes elegir tema oscuro dorado, claro suave o
  seguir el sistema.
- **Contacto y apoyo**: en Ajustes, correo a Dashgamingx@gmail.com y donación
  voluntaria con PayPal. Donar no desbloquea nada.

Las grabaciones viven en el espacio privado de la app: al desinstalar se
borran. Exporta antes lo importante.

## Legalidad en España

Grabar una conversación en la que participas no vulnera el secreto de las
comunicaciones, aunque la otra persona no lo sepa. Difundir el audio sí puede
vulnerar la intimidad de la otra persona, y grabar conversaciones ajenas en las
que no participas puede ser delito. Orientación general, no asesoramiento
jurídico. La app muestra notificación mientras graba; no anuncia nada a la otra
parte por ti.

## Privacidad, términos y Google Play

La app no tiene cuentas, publicidad, analítica ni permiso de internet. Las
grabaciones y sus datos se guardan solo en el espacio privado del móvil y solo
salen si el usuario los comparte o exporta. El correo de contacto y PayPal son
servicios externos que tratan los datos que el usuario decida facilitarles.

Debe usarse solo en llamadas en las que participe el usuario y cumpliendo la
ley de su país, incluido pedir consentimiento cuando sea obligatorio. No debe
usarse para grabar conversaciones ajenas ni difundir audios vulnerando la
intimidad de otras personas.

La versión actual está pensada para instalación directa. Publicarla tal cual en
Google Play es muy probablemente inviable: Google prohíbe pedir la API de
accesibilidad para grabar el audio remoto de llamadas y considera «call
recorder» un uso no válido de `READ_CALL_LOG` fuera de los supuestos
permitidos. El análisis y la lista de requisitos están en
`docs/publicacion-google-play.md`.

## Compilar desde el código

No usa Gradle: solo JDK 17 y el Android SDK (`platforms;android-35` y
`build-tools;35.0.0`, instalables con `sdkmanager` o Android Studio).

Windows (PowerShell):

```powershell
powershell -ExecutionPolicy Bypass -File .\build.ps1
```

Linux/macOS:

```bash
./build.sh
```

Ambos generan `dist/EcoLlamada-1.1.2.apk`. Para firmarlo, define la variable
de entorno `ECOLLAMADA_KEYSTORE_PASSWORD` con la contraseña de tu clave local.
**Guarda `ecollamada-dev.keystore` y no lo compartas ni lo subas al repositorio**:
con él se firman las actualizaciones; sin él habría que desinstalar la app
(perdiendo las grabaciones internas) para instalar una versión nueva.

## Estructura del proyecto

```
AndroidManifest.xml          Permisos mínimos y componentes
res/                         Icono, temas y configuración de accesibilidad
docs/                        Notas de publicación y monetización
docs/                        Página de descarga, privacidad y términos
src/es/dashgaming/ecollamada/
  EcoLlamadaApp.java         Registro local del último error
  MainActivity.java          Interfaz: lista, reproductor, ajustes, ayuda
  CallAccessibilityService.java  Detección de llamadas + primer plano
  RecordingEngine.java       AudioRecord -> nivelación -> AAC/M4A
  RecordingStore.java        SQLite local + archivos por año/mes
  FileShareProvider.java     Compartir sin AndroidX (content:// solo lectura)
  ManualRecordingService.java  Grabación manual en primer plano
  Prefs.java / Util.java / Recording.java
build.ps1 / build.sh         Compilación sin Gradle ni dependencias
Releases de GitHub           APK listo para instalar
```

## Limitaciones conocidas

- Solo llamadas telefónicas normales; no llamadas dentro de WhatsApp, Telegram
  u otras apps.
- Con auriculares, la voz del interlocutor apenas llega al micrófono (ver tabla).
- Si el móvil se apaga o la app muere en mitad de una grabación, ese archivo
  puede perderse (se escribe como `.part` y solo se convierte en `.m4a` al
  cerrar bien).
- El comportamiento de la captura depende del fabricante y la versión de
  Android; la pestaña Ayuda incluye un diagnóstico con el estado de permisos
  y accesibilidad para comprobarlo en tu móvil.
