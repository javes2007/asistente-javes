MODELO DE VOZ OFFLINE — BLACK VOICE
=====================================

Vosk español se instala automáticamente la primera vez que se inicia el asistente.

Modelo:
- Nombre: vosk-model-small-es-0.42
- Idioma: español
- Tamaño de descarga: aproximadamente 39 MB
- Licencia: Apache 2.0
- Fuente oficial: https://alphacephei.com/vosk/models/
- Descarga: https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip

La aplicación descarga el ZIP mediante HTTPS, comprueba su SHA-256 y extrae
el contenido en el almacenamiento privado de la aplicación. No es necesario
copiar carpetas a assets ni añadir el modelo al APK.

Si la descarga falla, comprueba la conexión a internet e inicia de nuevo el
asistente. Una vez instalado, el reconocimiento de voz funciona sin conexión.

Palabra de activación:
- Si se configura Picovoice y se incluyen los archivos .ppn/.pv correspondientes,
  se utiliza Porcupine.
- Si esos archivos o la AccessKey no están disponibles, se utiliza la gramática
  limitada de Vosk para detectar "Oye Black".
