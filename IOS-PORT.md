# Limusic → iOS (IPA)

Ce dossier contient le code de [limusic-android](https://github.com/SimoHypers/limusic-android)
(GPL‑3.0) et le travail de portage vers iOS.

---

## 0. État d'avancement

| Étape | État |
|---|---|
| Import du code + dépôt git + remote `upstream` | fait |
| Audit de l'architecture et des blocages | fait |
| Cibles iOS sur `common`, `domain`, `ktorExt`, `lastfm`, `listenTogether`, `lyricsService`, `kotlinYtmusicScraper`, `autoEqService`, `discord` | fait |
| Moteur Ktor Darwin + Brotli iOS | fait |
| Romanisation : japonais par le lexique système (`CFStringTokenizer`), chinois non exposé par iOS | fait |
| Solveur de signatures YouTube (QuickJS) compilé pour iOS | fait |
| Gate CI `ios-foundation` (compilation klib Apple) | fait, vert |
| Couche `core/data` KMP : Room, DataStore, fichiers, cookies, `AvPlayerMediaPlayer` | fait, compile |
| `composeApp` en `commonMain` + 75 `actual` iOS | fait, compile |
| Coquille `iosApp/` (XcodeGen) qui héberge `ComposeUIViewController` | faite |
| Icône iOS 1024 px depuis `app_icon.png` | faite |
| Workflow `ios-ipa` (framework + `xcodebuild` + zip `Payload`) | vert : IPA `arm64` de 31 Mo (Release) |
| IPA non signée à sideloader | produite par la CI (`dist/Limusic-unsigned.ipa`) |
| Écran verrouillé : `MPNowPlayingInfoCenter`, `MPRemoteCommandCenter`, interruptions, route | fait, validé sur l'iPhone |
| Updater, `AppVisible` et polling | iOS lit les releases de ce dépôt, propose la nouvelle et ouvre la page de l'IPA (v0.1.2) |
| Version en préparation | `v0.2.0` (branche `release/v0.2.0`, build Release ; validation iPhone avant publication) |
| Diagnostics | `app.log` + `boot.log` + `crash.log`, et le log unifié Apple (sous-système `com.simohypers.limusic`, catégories `boot`/`player`/`network`/`ui`) |
| Cohérence iOS : version lue depuis l'Info.plist, notes de version du dépôt iOS, capacités | fait |
| Deep links `limusic://` (`CFBundleURLTypes` + `onOpenURL`) | fait |
| Pré-résolution des deux pistes suivantes | fait |
| Téléchargements hors ligne : AAC dans `Documents/downloads`, lecture locale, réconciliation au lancement | fait, à valider sur l'iPhone |
| Égaliseur dix bandes : DSP C portable, `MTAudioProcessingTap` par item, presets AutoEq communs | fait, à valider à l'oreille |
| Sortie audio : picker AirPlay/Bluetooth/speaker d'Apple dans la feuille de sortie | fait |
| Fonctionnalités iOS restantes (PIP, Cast Google, widget, signature) | phases 3 et 4 |

La machine de développement reste sous Linux, sans JDK ni Xcode : chaque étape est vérifiée par
les workflows GitHub (`ios-foundation` pour les klibs, `ios-ipa` pour l'IPA), puis sur l'iPhone
par sideload.

---

## 1. Réponse courte

**On ne peut pas « convertir » cette app en IPA en une commande.**

Deux verrous, indépendants l'un de l'autre :

1. **Compiler pour iOS exige macOS + Xcode.** Cette machine est sous Linux : pas de SDK iOS,
   pas de `xcodebuild`, et Kotlin/Native ne linke pas les frameworks Apple ailleurs que sur macOS.
   Aucun outil ne contourne ça.
2. **Ce n'est pas une app web déguisée.** C'est une app Android native (~152 000 lignes de Kotlin,
   908 fichiers) qui utilise Media3 pour l'audio, des services Android, un widget, Android Auto,
   CameraX, WorkManager… Un port iOS est une **réécriture de la couche plateforme**, pas une
   conversion de binaire. Un APK ne se transforme jamais en IPA.

La bonne nouvelle : le projet est déjà architecturé en **Kotlin Multiplatform / Compose
Multiplatform** (736 fichiers dans `commonMain`, 162 déclarations `expect`, `ktor-client-darwin`
déjà présent dans le catalogue). L'UI et la logique métier sont donc *pensées* pour être partagées.

---

## 2. Ce qui a été changé dans ce dépôt

### `core/common`
- Ajout de `iosArm64()` et `iosSimulatorArm64()`.
- `Connectivity` utilisait `synchronized(this)`, qui n'existe que sur la JVM. Remplacé par le
  verrou `kotlinx.atomicfu.locks.SynchronizedObject`, le même choix que `ServerClock` dans
  `listenTogether`. La dépendance `atomicfu` est ajoutée à `commonMain`.
- Les fichiers Android-only (`watchConnectivity`, `DownloadFolder`) restent dans `androidMain` :
  ils ne sont référencés que par le point d'entrée Android.

### `ktorExt`
- Ajout des cibles iOS.
- `Engine.ios.kt` : moteur **Darwin** (NSURLSession), équivalent iOS du pool OkHttp.
- `BrotliEncoder.ios.kt` : **no-op** volontaire. NSURLSession négocie et décompresse `br` tout
  seul ; enregistrer un second décodeur décompresserait un corps déjà décompressé.
- `createBrotliEncoder()` (expect) remplacé par une extension `ContentEncodingConfig.brotli()`
  (expect/actual), ce qui permet à iOS de ne rien enregistrer sans casser l'appel
  `brotli(1.0F)` présent dans `kotlinYtmusicScraper` et `lyricsService`.
- `ktor-client-cio` déplacé de `commonMain` vers `androidMain` : il n'est utilisé que par
  `composeApp`, qui le déclare lui-même. Les cibles iOS ne le résolvent plus.
- `ktor-client-darwin` ajouté à `iosMain`.

### `lastfm` et `listenTogether`
- Ajout des cibles iOS. Ces deux modules n'utilisent que du Kotlin commun, du JSON, okio, atomicfu
  et Ktor : aucune couche `actual` à écrire.

### `core/domain`
- Ajout des cibles iOS. Le `commonMain` ne contient que des modèles, des interfaces et des
  annotations Room : aucun type Android, aucun Media3, aucun `expect`.
- `kotlin-parcelize` et KSP restent déclarés ; ils ne s'appliquent qu'aux compilations JVM, et
  aucune classe `@Parcelize` n'est utilisée.

### `lyricsService`
- Ajout des cibles iOS.
- `PlatformRomanizer.ios.kt` : `japanese()` et `chinese()` renvoient `null`, ce que les appelants
  traitent déjà comme « laisser la ligne telle quelle » (c'est écrit dans le contrat de l'`expect`).
- `RomanizationDictionaryPack.ios.kt` : `isReady()` renvoie `true`, `download()` réussit
  immédiatement — aucune UI de téléchargement inutile.
- `kotlin-reflect` déplacé de `commonMain` vers `androidMain` : il n'était importé nulle part et
  n'a pas de build Kotlin/Native.

### `kotlinYtmusicScraper`
- Ajout des cibles iOS. `quickjs-kt` 1.0.15 publie des klibs `iosArm64`/`iosSimulatorArm64`, donc
  `FaradayCipherEngine` et le solveur `n`/signature fonctionnent sans réécriture.
- `MessageDigest` remplacé par `okio` (`sha1()`, `sha256()`, `hex()`) ; `java.time.Instant` par
  `kotlin.time.Clock` ; `String.format("%02x")` par `toString(16).padStart(...)`.
- `MapExt.kt` supprimé : `asMap()` n'était utilisé nulle part et reposait sur `kotlin-reflect`,
  absent de Kotlin/Native.
- `@Volatile` de `RemotePlayerConfigStore` importé explicitement depuis `kotlin.concurrent`
  (l'import implicite JVM n'existe pas sur Native).
- `Ytmusic.ios.kt` : pays et langue via `NSLocale`.
- `Extractor.ios.kt` : le moteur de cipher est branché sur `Darwin` ; `webPoTokens()` et
  `liveHlsUrl()` renvoient `null` pour l'instant (BotGuard via `WKWebView` et HLS live via
  PipePipe/BravePipe restent à faire).

### `autoEqService` et `discord`
- Ajout des cibles iOS. Ktor et le JSON uniquement, aucun `actual` à écrire.

### CI
- `.github/workflows/ios-foundation.yml` : compile les quatre modules pour `iosArm64` et
  `iosSimulatorArm64` sur un runner macOS 15. Déclenchement manuel (`workflow_dispatch`).
- `.github/workflows/ios-smoke.yml` : build Debug pour le simulateur, lancement réel, contrôle de
  `startup done` et `first composition`, journaux en artefact. Manuel, ou sur une PR étiquetée
  `ci:smoke` pour permettre à un contributeur sans Mac de tester sa branche.

---

## 3. Ce que l'audit a révélé (à traiter aux phases suivantes)

| Module | Blocage | Solution prévue |
|---|---|---|
| `core/domain` | `kotlin-parcelize` déclaré (inutilisé), KSP/Room | cibles iOS ajoutées ; à surveiller en CI |
| `core/data` | Room + KSP, DataStore, OkHttp/Media3, 16 `expect` | Room KMP, DataStore KMP, actuals iOS, Keychain |
| `kotlinYtmusicScraper` | QuickJS / Faraday sur `androidMain`, PO token WebView | cibles iOS ajoutées ; cipher OK, PO token et HLS live encore stubbés |
| `lyricsService` | kuromoji/pinyin4j sur `androidMain` | actuals iOS no-op ajoutés |
| `media3`, `media3-ui` | bibliothèques Android pures | remplacer par AVPlayer / AVAudioEngine |
| `cast-empty`, `crashlytics-empty` | `android.library` | stubs iOS ou suppression des dépendances |
| `composeApp` | Coil/OkHttp, CIO, Media3, CameraX, 55 `expect` | cible CMP iOS + actuals UI + lecteur |
| `androidApp` | activité, services, widget, Android Auto | coquille Xcode + WidgetKit/CarPlay |

Détail utile : les modules déclarent déjà `iosArm64`/`iosSimulatorArm64` nulle part, mais les
commentaires du code mentionnent explicitement Darwin et « the iOS compilation, which gets a no-op
actual » — l'architecture était anticipée.

---

## 3 bis. Premier lancement sur l'iPhone : ce qui a cassé

L'IPA s'installe et démarre (les logs s'écrivent), puis se ferme instantanément. Le rapport `.ips`
a donné la pile exacte : `androidx.compose.ui.uikit.PlistSanityCheck` appelle `error()` parce que
`Info.plist` n'a pas `CADisableMinimumFrameDurationOnPhone = true` (le garde-fou ProMotion/120 Hz de
Compose Multiplatform 1.12). L'exception est levée sur une queue de fond, donc le processus avorte
sans passer par notre code de démarrage.

Deuxième crash latent trouvé dans la foulée : `SharedViewModel` demande `CacheRepository`, liaison
Koin déclarée uniquement dans le module Android `core/media/media3`, et `DownloadHandler` manquait
aussi (injecté paresseusement par plusieurs écrans). Corrigé par des `actual` iOS honnêtes
(`IosCacheRepository` répond 0, `IosDownloadHandler` refuse les téléchargements — les deux sont
depuis remplacés par le cache et le moteur de téléchargement réels), et par un traçage
de démarrage : chaque étape écrit `Documents/logs/boot.log` de façon synchrone, et un échec de
démarrage affiche l'exception à l'écran au lieu de quitter.

### Deuxième lancement : l'app tourne, le son ne sort pas

`boot.log` va jusqu'à `startup done`, la connexion YouTube aboutit, puis :

```
I/Playback: now playing "Kwik Trip" (1lXEDcw3RQs)
E/Player Error: onPlayerError (-11800): Opération impossible
```

Deux causes, toutes deux dans la couche iOS :

1. La file ne transporte que l'identifiant vidéo (`uri = videoId`). Sur Android, le
   `MediaSourceFactory` d'ExoPlayer le résout en URL au moment du chargement. `AvPlayerMediaPlayer`
   passait cet identifiant à `NSURL.URLWithString`, soit une URL relative sans schéma : AVPlayer
   échoue immédiatement en `AVErrorUnknown` (-11800). Le lecteur iOS résout désormais lui-même via
   `StreamRepository`, réutilise la ligne de format tant qu'elle n'a pas expiré, et retire le
   paramètre `range=0-…` qu'ExoPlayer a besoin de recevoir mais qu'AVPlayer gère par en-têtes.
2. Même avec une URL valide, le réglage de qualité par défaut demandait l'itag Opus 774/251, servi
   en WebM. AVPlayer n'a pas de démultiplexeur WebM. Le résolveur choisit maintenant les renditions
   MP4/AAC (139/140/141) quand `playsWebmOpus` est faux, et garde Opus sur Android.

### Troisième constat : chaque piste faisait le double de sa durée

Sur 0.1.1, une piste de 3:44 s'affichait à 7:28, le son s'arrêtait à la moitié de la barre et
l'app continuait à « jouer » en silence jusqu'à la fausse fin (corrigé en 0.1.2). Les fichiers ne
sont pas en cause :
`ffprobe` et les atomes `mvhd`/`mdhd`/`tkhd`/`elst`/`sidx` du flux itag 140 donnent tous la bonne
longueur. Mais AVFoundation lit ces MP4 fragmentés de googlevideo (`ftyp dash`, `sidx` en tête)
comme deux fois plus longs, et ne notifie jamais la fin réelle.

Le lecteur garde donc la longueur du catalogue (`lengthSeconds` de la ligne de format, à défaut
`contentLength / bitrate`) dès que l'item annonce plus de 3 s de trop. La position, la barre de
recherche et la reprise sont plafonnées dessus, et la file avance à la fin réelle au lieu
d'attendre une notification qui n'arrive pas. Une position de reprise enregistrée sous l'ancienne
durée (par ex. 232 s pour une piste de 224 s) repart du début.

## 4. Stratégie retenue : porter le vrai projet, par phases

On garde le code, on ajoute une cible iOS, et on remplace la couche Android par des `actual` iOS.
C'est plus long qu'un MVP SwiftUI séparé, mais c'est la seule voie qui garde Limusic *entier*
(comptes, paroles, Last.fm, Listen Together, téléchargements, thèmes…).

### Phase 0 — Fondations (faite ici)
- [x] Code importé, dépôt git initialisé, licence GPL‑3.0 conservée.
- [x] Audit et document.
- [x] Cibles iOS sur `core/common`, `ktorExt`, `lastfm`, `listenTogether`.
- [x] Gate CI de compilation Apple.
- [x] Dépôt GitHub : à pousser (§6).

### Phase 1 — Cœur partagé qui compile pour iOS
- [x] `ktorExt` : Darwin + Brotli.
- [x] `common`, `domain`, `lastfm`, `listenTogether`, `lyricsService`, `autoEqService`, `discord`.
- [x] `kotlinYtmusicScraper` : cibles iOS, cipher QuickJS, locale.
- [ ] `kotlinYtmusicScraper` : PO token BotGuard via `WKWebView`, HLS live.
- [x] `core/data` : Room KMP, DataStore KMP, fichiers, device name, cookies, `AvPlayerMediaPlayer`.
- [x] Critère de sortie : `:kotlinYtmusicScraper:compileKotlinIosArm64` et
      `:data:compileKotlinIosArm64` passent en CI.
- [ ] Keychain à la place des SharedPreferences Android pour les secrets.

### Phase 2 — UI + lecteur
- [x] Activer la cible iOS de Compose Multiplatform sur `composeApp`.
- [x] Remplacer les `expect` d'UI par leurs `actual` iOS (barres système, permissions,
      partage, caméra, WebView, volume, pickers, Bitmap/ImageIo…).
- [x] Retirer `coil-network-okhttp` du common (fetcher Ktor/Darwin côté iOS).
- [x] Lecteur `AVPlayer` + file d'attente + vidéo (couche `core/data`).
- [x] Coquille `iosApp/` (XcodeGen) qui héberge `ComposeUIViewController`.
- [x] `MPNowPlayingInfoCenter` + `MPRemoteCommandCenter` pour l'écran verrouillé.
- [x] Audio background, interruptions d'appel et débranchement des écouteurs.
- [x] `PlatformCapabilities` : les réglages Android-only (égaliseur, crossfade, normalisation,
      stockage, sauvegarde) sont masqués sur iOS au lieu d'échouer ; `downloads` est passé à `true`
      avec le moteur de la phase 3.
- [x] Version affichée lue depuis `CFBundleShortVersionString` (`MARKETING_VERSION`), « What's new »
      branché sur `exlgame/limusic-ios`.
- [x] Deep links `limusic://` : `CFBundleURLTypes` dans l'Info.plist, `onOpenURL` côté SwiftUI,
      `handleOpenUrl` côté Kotlin (retour Discord, partages, invitations de salon).
- [x] Pré-résolution des deux entrées suivantes de la file pendant la lecture.
- [x] Reprise en cours de piste : un item qui cale (horloge arrêtée, `waiting`) ou meurt
      (`AVPlayerItemFailedToPlayToEndTime`) est rechargé à la même seconde avec une URL
      fraîchement signée, trois essais, puis l'erreur est remontée pour que la file avance.
- [x] Journal de diagnostic : chaque changement d'état du lecteur (position, durée, raison),
      les interruptions audio, les changements de route et les passages en arrière-plan ou
      sous pression mémoire laissent une ligne dans `app.log`.
- [x] « Signaler un bug » et « Suggérer une idée » ouvrent les formulaires de ce dépôt ; les
      résumés des pages Réglages ne citent plus les fonctions masquées sur iOS.
- [x] Mise à jour : l'app compare sa version aux releases de ce dépôt, propose la nouvelle au
      lancement et ouvre la page GitHub de l'IPA (iOS ne peut pas installer un binaire elle-même).
      « Vérifier les mises à jour » et « Bandeau de mise à jour » sont de nouveau visibles sur iOS.
- [x] Égaliseur dix bandes (`MTAudioProcessingTap`), voir ci-dessous.
- [ ] Crossfade (AVAudioEngine), PIP, Chromecast, QR caméra réels.
- [x] Critère de sortie : l'app se lance sur l'iPhone et lit un morceau.

### Phase 3 — Le reste
- [x] Téléchargements hors ligne (`IosDownloadHandler`), lecture locale et réconciliation au
      lancement.
- [ ] Sauvegarde/restauration, partage d'images.
- [ ] Widget WidgetKit, CarPlay (optionnel, entitlement Apple).
- [ ] Signature, icônes, TestFlight.

Le moteur de téléchargement iOS vit dans `core/data/src/iosMain/.../IosDownloadHandler.kt` et
`download/IosDownloads.kt`. Il résout l'URL avec le même `StreamRepository` que le lecteur
(`isDownloading = true`, donc la variante AAC que `StreamRepositoryImpl` choisit déjà pour
AVPlayer), l'écrit dans un `.part` puis le renomme en `Documents/downloads/<videoId>.m4a` (exclu
de la sauvegarde iCloud) et met à jour la ligne `song`. `AvPlayerMediaPlayer.resolveUri` préfère
cet fichier à toute URL ; `IosCacheRepository` répond avec ces mêmes fichiers, ce qui donne la
taille pour l'onglet Bibliothèque et permet à `checkIsRestoring()` de repérer une ligne dont le
fichier a disparu. `checkIsRestoring()` réconcilie aussi le dossier au lancement : les `.part`
abandonnés sont supprimés et les lignes restées en « téléchargement » repassent à
« non téléchargé ».

Chaque fichier terminé a un reçu `Documents/downloads/<videoId>.receipt` de la forme
`<octets>|<sha256>`, écrit pendant que les octets passaient (le hachage ne coûte donc rien). Au
lancement, les reçus sont vérifiés : un fichier dont la taille ou l'empreinte ne correspond plus est
supprimé et sa ligne repasse à « non téléchargé », et un fichier sans reçu (téléchargé avant cette
version, ou copié à la main) est adopté plutôt qu'effacé. Les bornes sont dans
`core/common/.../OfflineDownloads.kt`, testables sans appareil : identifiant sûr pour un nom de
fichier, 512 Mo par piste, 4 Go de bibliothèque et 512 Mo toujours libres sur le disque. Un flux dont
la longueur annoncée n'est pas arrivée en entier échoue au lieu de laisser une demi-chanson.

Limites de ce premier lot, écrites dans le README : téléchargement seulement quand l'app est au
premier plan (pas de `URLSession` d'arrière-plan), pas de choix de dossier, pas de verrou Wi-Fi,
pas de reprise d'un `.part` interrompu, et audio uniquement (une vidéo n'est pas téléchargée).

L'égaliseur vit dans `iosApp/Limusic/Audio` : `LiEqualizerDSP.c` est le filtre (mêmes centres 31 Hz –
16 kHz, Q = 1,41 et préampli que l'`AudioProcessor` Android, d'où les presets AutoEq partagés), et
`LiAudioEqualizer.m` l'attache à chaque `AVPlayerItem` par un `MTAudioProcessingTap`. Le côté Kotlin
(`IosEqualizer`) garde la courbe et la réapplique à chaque item que le lecteur crée — changement de
piste, reprise après erreur — sinon un réglage ne s'entendrait qu'au redémarrage. Une courbe plate
retire l'`AVAudioMix` au lieu de faire tourner un filtre neutre, et un tap qui ne reçoit pas de
frames (certaines routes AirPlay, HLS) le signale puis laisse passer le son plutôt que de le couper.
Le workflow `native-tests` compile le même fichier C sur Ubuntu et vérifie les bandes, le préampli et
la rampe de lissage, sans runner macOS.

Idée et base de code reprises du fork `extremofr4n/limusic-ios` (Francisco), même licence GPL-3.0.

### Romanisation japonaise

`CFStringTokenizer`, avec la locale `ja_JP` et l'attribut `LatinTranscription`, donne une lecture
contextuelle des kanji (生 se lit *nama*, *sei* ou *u* selon le mot) : c'est exactement ce qu'une
table ne sait pas faire, et le lexique est fourni par iOS, donc aucun dictionnaire à embarquer. Les
kana non transcrits passent par le `KanaRomanizer` partagé. Une ligne uniquement en kanji est
ambiguë (japonaise ou chinoise) : elle n'est lue comme japonaise que si le japonais est activé et que
le chinois est désactivé ou indisponible sur la plateforme — iOS n'expose pas de lexique pinyin, donc
le chinois y renvoie toujours `null`. La correction Hepburn de っち (*matcha*) et de ん devant voyelle
ou y (*shin'ya*) est partagée avec Android.

### Phase 4 — Distribution
- [ ] IPA non signé via CI → signature Sideloadly/AltStore (§5).
- [ ] Plus tard : compte développeur Apple (99 $/an) pour TestFlight / 1 an de validité.

---

## 5. Comment obtenir un IPA sideloadable

L'IPA est produite par le workflow **iOS IPA** (`.github/workflows/ios-ipa.yml`) sur un runner
macOS : XcodeGen génère `iosApp/Limusic.xcodeproj`, une phase de build Xcode exécute
`:composeApp:embedAndSignAppleFrameworkForXcode` (framework + ressources Compose), puis :

```bash
xcodebuild -project iosApp/Limusic.xcodeproj \
  -scheme Limusic -configuration Debug \
  -sdk iphoneos -derivedDataPath build \
  CODE_SIGNING_ALLOWED=NO CODE_SIGNING_REQUIRED=NO
mkdir -p Payload && cp -R build/Build/Products/Debug-iphoneos/Limusic.app Payload/
zip -r Limusic-unsigned.ipa Payload
```

Lancer « iOS IPA » depuis l'onglet Actions, puis télécharger l'artefact
`Limusic-unsigned-ipa-Release` (~31 Mo) ou `Limusic-unsigned-ipa-Debug` selon la configuration.

> **Pourquoi la v0.1.0 était en Debug, et la v0.1.1 en Release ?** Le link release de
> Kotlin/Native (LTO complet sur toute l'app Compose) était le vrai obstacle mémoire : 4 Go puis
> 5 Go de tas mouraient dans `DevirtualizationAnalysis`, 8 Go dans
> `RemoveRedundantCallsToStaticInitializersPhase` (cette phase déplie un call graph sur
> `Int.MAX_VALUE` de sites). La combinaison retenue - runner Intel 14 Go, tas de 10 Go, phases
> `DevirtualizationAnalysis` et `RemoveRedundantCallsToStaticInitializersPhase` désactivées
> (`-Plimusic.leanReleaseLink=true`) - linke l'app en ~80 minutes. Le premier passage complet a
> été coupé par le timeout du job (90 min) quelques secondes après la fin du link ; il est passé
> à 150 minutes. Le link se fait d'abord seul, puis la phase Xcode
> `embedAndSignAppleFrameworkForXcode` retrouve le framework à jour et ne fait que le copier.
> Debug reste disponible pour le développement local (link court, binaire plus gros).

Puis, sur ton PC (Windows ou Mac) ou depuis l'iPhone :

1. **Sideloadly** (Windows/Mac) ou **AltStore** : connecte l'iPhone, glisse l'IPA,
   connecte-toi avec ton Apple ID.
2. Avec un **Apple ID gratuit** : l'app tourne **7 jours**, 3 apps max, il faut re-signer.
3. Avec un **compte développeur payant** (99 $/an) : 1 an, TestFlight possible.

> Une IPA non signée ne s'installe pas telle quelle : iOS refuse tout binaire non signé.
> La CI ne peut donc pas produire un IPA « prêt à installer », seulement l'IPA à signer.

---

## 6. Publier sur ton GitHub

Le dossier est déjà un dépôt git avec ses commits. Il ne manque que le dépôt distant et
l'authentification.

### Option A — GitHub CLI (recommandé)
```bash
mkdir -p ~/.local/bin
curl -fsSL https://github.com/cli/cli/releases/latest/download/gh_*_linux_amd64.tar.gz \
  | tar -xz -C /tmp && cp /tmp/gh_*/bin/gh ~/.local/bin/
export PATH="$HOME/.local/bin:$PATH"

gh auth login            # GitHub.com → HTTPS → login par navigateur
gh repo create <ton-compte>/limusic-ios --private --source=. --remote=origin --push
```

### Option B — à la main
```bash
git remote add origin git@github.com:<ton-compte>/limusic-ios.git
git push -u origin main
```

### Remarques
- Le projet amont est sous **GPL‑3.0** : un port dérivé doit rester GPL‑3.0 et publier ses sources.
  `LICENSE` et l'attribution à SimoHypers / SimpMusic sont conservés.
- Pense à `git config user.name` / `user.email` avant de pousser.
- Le remote `upstream` pointe vers le dépôt Android pour suivre les mises à jour.
- Une fois poussé, lance **Actions → iOS foundation → Run workflow** : c'est le premier verdict
  réel sur la compilation Apple.

---

## 7. Réalité des délais

| Jalon | Effort réaliste |
|---|---|
| Phase 0 (faite) | 1–2 jours |
| Cœur partagé compilant sur iOS | 1–2 semaines |
| UI + lecteur utilisables | 3–6 semaines |
| Parité complète | plusieurs mois |

Aucune de ces phases ne peut être exécutée *et testée* sur cette machine Linux : la CI macOS
est l'environnement de build, et un iPhone physique est nécessaire pour valider la lecture,
le sideloading et les sessions audio.
