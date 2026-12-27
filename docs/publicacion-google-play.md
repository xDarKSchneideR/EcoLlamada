# EcoLlamada: monetización y publicación en Google Play

Análisis preparado el 27 de diciembre de 2026 a partir de la documentación
oficial de Google Play citada al final. No es asesoramiento jurídico ni fiscal.

## Veredicto corto

El modelo económico que plantea Oscar —aplicación gratuita, todas las
funciones disponibles y apoyo voluntario por PayPal— es razonable en sí mismo.

El problema no es cobrar o pedir apoyo. El problema es publicar **esta versión
concreta** en Google Play: su mecanismo principal choca con dos políticas de
Google. Tal como está, lo más probable es que la revisión la rechace.

## 1. Donación o propina por PayPal

EcoLlamada 1.1.2 incluye:

- Contacto: `Dashgamingx@gmail.com`.
- Apoyo voluntario: `https://paypal.me/DarkSchneideR`.
- Texto explícito de que donar no desbloquea funciones ni ventajas.

La política de pagos de Google Play exige su sistema de facturación para
funciones, contenido o servicios digitales de pago, pero excluye los pagos
entre particulares (*peer-to-peer*) y las donaciones exentas de impuestos.
Google ha aclarado en su comunidad de desarrolladores que una propina puede
tratarse como pago entre particulares cuando va al creador y no concede acceso
a contenido, funciones, insignias ni ningún otro beneficio.

Para reducir el riesgo de rechazo en una hipotética versión de Play:

1. Mantener todas las funciones gratis para todo el mundo.
2. No ofrecer recompensas, insignias, acceso anticipado, soporte prioritario
   ni ninguna ventaja a quien done.
3. No presionar con avisos repetidos ni bloquear el uso hasta donar.
4. En la versión de Play, valorar llamar al botón «Apoyar al desarrollador»
   en lugar de «Donar», porque «donación» puede hacer pensar al revisor en una
   organización benéfica exenta de impuestos, que no es el caso.
5. Dejar claro que el pago se realiza fuera de la app, en PayPal, y que no es
   una compra de funciones.

Aun así, la aclaración sobre propinas no elimina el riesgo de una revisión
inicial desfavorable y una apelación. Además, en España esos ingresos deben
tratarse fiscalmente de forma correcta; conviene consultarlo con un gestor
antes de recibir dinero de forma habitual. PayPal también puede aplicar sus
propias comisiones y condiciones.

## 2. Bloqueo principal: accesibilidad para grabar la otra voz

EcoLlamada usa un servicio de accesibilidad que no lee la pantalla. Su función
es evitar que Android silencie el micrófono durante la llamada y poder captar,
a través del micrófono, la voz del interlocutor que sale por el auricular o el
altavoz.

Google anunció expresamente que la API de accesibilidad «no está diseñada para
grabar el audio remoto de llamadas y no puede solicitarse para ello». Es
exactamente el uso que hace EcoLlamada, aunque técnicamente capture el
micrófono y no el canal digital interno.

Además, al no ser una herramienta de accesibilidad para personas con
discapacidad, una app que use esa API debe:

- Completar la declaración de accesibilidad en Play Console.
- Mostrar dentro de la app una divulgación destacada y separada.
- Explicar qué datos se acceden y para qué.
- Obtener consentimiento afirmativo antes de enviar al usuario a activarla.
- Aportar un vídeo de demostración del flujo completo.

Cumplir la divulgación no corrige el uso prohibido para grabar audio remoto.

## 3. Segundo bloqueo: registro de llamadas

EcoLlamada pide `READ_CALL_LOG` para completar nombre, número y dirección de
cada grabación.

Google restringe ese permiso, en general, a la app predeterminada de teléfono,
SMS o asistente, y a una lista cerrada de excepciones. En su lista de usos no
válidos aparece expresamente **«Call recorder»** (grabadora de llamadas).

Por tanto, una versión para Play tendría que eliminar `READ_CALL_LOG` o
convertirse en la app telefónica predeterminada. Convertirse en marcador
predeterminado es un proyecto mucho mayor y tampoco resolvería por sí solo la
prohibición de usar accesibilidad para grabar la voz remota.

## 4. Opciones reales

### A. Distribución directa de la versión completa — recomendada

Mantener EcoLlamada completa fuera de Google Play:

- APK firmado en una web propia, GitHub Releases u otro canal controlado.
- Descarga gratuita, contacto por correo y apoyo voluntario por PayPal.
- Actualizaciones manuales o aviso dentro de la web.
- Explicar con transparencia la instalación fuera de la tienda, los ajustes
  restringidos y por qué se necesita accesibilidad.

Ventajas: conserva la función que Oscar ha probado y funciona en su Note20
Ultra. Inconvenientes: menos descubrimiento, más fricción al instalar y
posibles avisos de Play Protect.

### B. Versión reducida para Google Play

Crear una edición distinta, sin accesibilidad y sin `READ_CALL_LOG`, por
ejemplo:

- Grabadora manual de notas de voz.
- Organizador de audios importados, incluidos archivos generados por la
  grabadora nativa del fabricante cuando exista.
- Renombrado, notas, favoritas, búsqueda, exportación y compartir.
- Contacto y apoyo voluntario.

Sería publicable con mucha más facilidad, pero ya no grabaría automáticamente
ambas voces de una llamada. No debe anunciarse como si lo hiciera.

### C. Intentar publicar la versión completa tal cual

Es posible preparar la ficha y enviarla a revisión, pero la expectativa
realista es el rechazo por accesibilidad y registro de llamadas. No conviene
ocultar el mecanismo ni declarar un uso distinto: eso puede provocar la
suspensión de la app o de la cuenta de desarrollador.

## 5. Requisitos si se prepara una versión para Play

Además de resolver los bloqueos anteriores:

- Cuenta de desarrollador de Google Play: pago único de 25 USD y verificación
  de identidad.
- Si la cuenta personal se creó después del 13 de noviembre de 2023: prueba
  cerrada con al menos 12 probadores inscritos continuamente durante 14 días
  antes de solicitar acceso a producción.
- Paquete Android App Bundle (`.aab`), no solo APK.
- Desde el 31 de agosto de 2026, las apps nuevas deben dirigirse a Android 16
  (API 36) o superior. EcoLlamada 1.1.2 se dirige a API 35, así que habría que
  actualizarla y probarla.
- Política de privacidad en una URL pública, enlazada en la ficha y dentro de
  la app.
- Formulario de seguridad de los datos, aunque la app no recopile ni comparta
  datos.
- Clasificación de contenido, público objetivo y declaración de anuncios.
- Declaraciones de permisos y servicios en primer plano que correspondan.
- Ficha honesta: limitaciones por dispositivo, auriculares y altavoz, sin
  prometer grabación digital perfecta de ambas voces.
- Icono, capturas, gráfico destacado, descripción y correo de soporte.
- Términos de uso y aviso legal por país: consentimiento para grabar cuando
  la ley lo exija y prohibición de grabar conversaciones ajenas.

## 6. Privacidad y términos que ya incluye la app

La pestaña Ayuda de EcoLlamada 1.1.2 resume:

- Sin cuentas, publicidad, analítica ni permiso de internet.
- Grabaciones y metadatos guardados solo en el espacio privado del móvil.
- Nada sale del dispositivo salvo que el usuario comparta o exporte.
- Correo y PayPal son servicios externos elegidos por el usuario.
- Uso solo en llamadas propias y conforme a la ley aplicable.
- Sin garantía de grabación perfecta en todos los dispositivos.
- Donación voluntaria sin compra ni desbloqueo de funciones.

Para Play haría falta publicar ese contenido, ampliado y fechado, como
política de privacidad y términos en una página web pública. Dentro de la app
debería enlazarse también esa URL.

## 7. Otras formas de monetizar

- **Funciones premium con Google Play Billing:** viable en una versión de
  Play, pero añade la librería de facturación y rompe el objetivo de cero
  dependencias. Todo lo que desbloquee funciones digitales debe pagarse por
  el sistema de Google, salvo excepciones aplicables.
- **Publicidad:** mal encaje. Exigiría internet y un SDK publicitario, con más
  datos, permisos y declaraciones, en una app cuya ventaja es la privacidad.
- **Precio de descarga:** posible en Play, pero Oscar prefiere que sea
  gratuita.
- **Apoyo voluntario externo:** el modelo más coherente con EcoLlamada,
  siempre que no conceda ventajas.

## Fuentes oficiales consultadas

- Pagos de Google Play:
  https://support.google.com/googleplay/android-developer/answer/9858738?hl=en-GB
- API de AccessibilityService:
  https://support.google.com/googleplay/android-developer/answer/10964491?hl=en-GB
- Anuncio de política de abril de 2022 sobre audio remoto de llamadas:
  https://support.google.com/googleplay/android-developer/answer/14554743
- Permisos SMS y registro de llamadas:
  https://support.google.com/googleplay/android-developer/answer/10208820?hl=en
- Pruebas para cuentas personales nuevas:
  https://support.google.com/googleplay/android-developer/answer/14151465?hl=en
- Nivel de API objetivo:
  https://support.google.com/googleplay/android-developer/answer/11926878?hl=en-GB
- Seguridad de los datos:
  https://support.google.com/googleplay/android-developer/answer/10787469?hl=en-GB
