# NEXO progress (resume point)
Package com.nexo.app. Repo target: eddiche1/NEXO. Release asset name: nexo.apk.
Done: gradle, keystore (app/nexo.keystore), icons, manifest, res.
Next files (in order): Norm.kt, Dictionary.kt, Interpreter.kt, Actions.kt, Voice.kt (Speaker+Listener), Engine.kt, NexoService.kt, NexoAccessibility.kt, Updater.kt, MainActivity.kt (UI).
Then: python checks, zip nexo.zip (no .github), build.yml (Releases), send.
UPDATE: written Norm.kt, Dictionary.kt, Apps.kt, Interpreter.kt (Cmd sealed class; Missing -> engine asks then re-interprets old+new text).
Next: Actions.kt, Voice.kt (Speaker+Listener), Engine.kt, NexoService.kt, NexoAccessibility.kt, Updater.kt, MainActivity.kt.
UPDATE 2: written Actions.kt, Voice.kt, Engine.kt (NexoState, Prefs, Engine), NexoService.kt, NexoAccessibility.kt, Updater.kt. Manifest has SYSTEM_ALERT_WINDOW.
Next: MainActivity.kt (Compose UI: Home tab w/ setup checklist + update card, Dictionary tab w/ add dialog, Help tab). Then checks, zip nexo.zip, build.yml (Releases, -PappVersionCode=run_number), send, memory note.
UPDATE 3: ALL CODE WRITTEN + logic tested locally (Interpreter). Delivered out3/nexo.zip + out3/build.yml. Remaining: user installs; fix any build errors from log.
