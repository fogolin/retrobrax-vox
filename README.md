# Retrobrax Vox

Offline voice assistant for Android head units. Say **"Hey Vox"** (em
português: **"Ei Vox"**; en español: **"Oye Vox"**) and drive: navigation,
music, volume and apps, in Brazilian Portuguese, English and Latin American
Spanish. No account, no activation code, no internet needed. An open alternative to paid closed assistants like Toppal Voice, built
on a UIS7862 unit.

## How it works

```
mic ─► "Hey Vox" ─► speech-to-text ─► command rules ─► action ─► spoken reply
       (Vosk,        (Vosk, offline)   (per language)   (Android    (Android TTS)
        grammar)                                         intents)
```

Details: [docs/ARCHITECTURE.md](docs/ARCHITECTURE.md).

## Commands

| Português | English | Español | Does |
|---|---|---|---|
| me leva para o aeroporto · rota para o posto shell | navigate to the airport | llévame al aeropuerto | Waze (or Google Maps) |
| me leva pra casa · rota pro trabalho | take me home · go to work | llévame a casa · vamos al trabajo | Saved addresses |
| toca Legião Urbana · coloca um jazz | play Metallica | pon a Maná · pon algo de jazz | Spotify search & play |
| pausa · continua · próxima · anterior | pause · resume · next · previous | pausa · continúa · siguiente · anterior | Media keys |
| aumenta o volume · abaixa o som · mudo | volume up · turn it down · mute | súbele · baja el volumen · silencio | Music volume |
| volume cinquenta · volume no máximo | set volume to thirty | volumen al cincuenta · volumen al máximo | Volume in % |
| abre o Waze · abre a câmera | open Spotify | abre Waze · abre la cámara | Opens the app, tolerating mishearing |
| liga pra mãe | call mom | llama a mamá | **Not yet**: waits for head-unit discovery |
| cancela | never mind | olvídalo | Stops listening |

"Por favor" / "please" and the wake phrase in the same breath ("ei vox,
pausa", "oye vox, pausa") are fine.

## Install

Download the APK from [Releases](https://github.com/fogolin/retrobrax-vox/releases)
on the unit and open it, or `adb install -r retrobrax-vox-<version>.apk`.
Then follow [First run](docs/operations/HEAD_UNIT.md#first-run): microphone,
"apps em segundo plano", addresses, and mapping the steering-wheel voice key to
**"Vox: falar"**.

## Build

Requirements: JDK 17+ and the Android SDK (compileSdk 36), or Android Studio.

```bash
scripts/install-hooks.sh       # once: commit-message hook
scripts/fetch-models.sh        # speech models into app/src/main/assets/models/ (~180 MB, sha256-checked)
./gradlew testDebugUnitTest    # unit tests
./gradlew assembleDebug        # app/build/outputs/apk/debug/app-debug.apk
scripts/ci-local.sh            # everything CI runs
```

### Speech models

Without `scripts/fetch-models.sh` the app still builds; it then says the model
is missing. To keep the APK small, skip bundling and push a model to the unit
instead:

```bash
adb push vosk-model-small-pt-0.3 /sdcard/Android/data/com.retrobrax.vox.debug/files/models/pt-BR
```

(`com.retrobrax.vox` for a release build; `en-US` for English, `es-419` for
Spanish.)

## Contributing

Branch, `type(scope): what` commits, `scripts/ci-local.sh`, then a draft pull
request. The flow and the gates: [docs/operations/TESTING.md](docs/operations/TESTING.md).
Releases: [docs/operations/RELEASE.md](docs/operations/RELEASE.md). All docs:
[docs/README.md](docs/README.md).

## License

Retrobrax Vox is free software: you can redistribute it and/or modify it under the terms of the
GNU General Public License as published by the Free Software Foundation, either version 3 of the
License, or (at your option) any later version. See [LICENSE](LICENSE).

The Vosk speech models downloaded by `scripts/fetch-models.sh` come under their own licenses;
check each model's license on alphacephei.com/vosk/models before redistributing an APK that
bundles them.
