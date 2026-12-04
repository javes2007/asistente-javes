GUÍA DE MODELOS OFFLINE PARA BLACK VOICE (Android 13 / Helio G37)
================================================================

1) MODELO VOSK EN ESPAÑOL (OBLIGATORIO PARA COMANDOS OFFLINE)
------------------------------------------------------------
- Descarga oficial gratuita (~39 MB):
  https://alphacephei.com/vosk/models/vosk-model-small-es-0.42.zip
- Descomprime el ZIP y renombra la carpeta resultante a:
  vosk-model-small-es
- Colócala exactamente en:
  app/src/main/assets/vosk-model-small-es/
  (Dentro deben estar las subcarpetas am/, conf/, graph/, ivector/)

2) PALABRA DE ACTIVACIÓN "OYE BLACK" CON PICOVOICE PORCUPINE (RECOMENDADO)
---------------------------------------------------------------------------
- Crea una cuenta gratuita en https://console.picovoice.ai/
- Copia tu AccessKey y pégalo en:
  a) La pantalla principal de la app ("Picovoice AccessKey"), O
  b) La constante DEFAULT_PICOVOICE_ACCESS_KEY en AssistantConfig.java
- En Picovoice Console -> Porcupine Wake Word:
  - Idioma: Spanish (es)
  - Frase: Oye Black
  - Plataforma: Android
- Descarga el archivo .ppn y el modelo español porcupine_params_es.pv (desde el repo oficial de Picovoice Porcupine) y colócalos en:
  app/src/main/assets/porcupine/oye_black_es_android.ppn
  app/src/main/assets/porcupine/porcupine_params_es.pv

NOTA: Si falta la AccessKey o los archivos .ppn/.pv, la app cambia automáticamente a Vosk con gramática limitada ["oye black", "[unk]"] para que siga funcionando de forma 100% gratuita y offline.
