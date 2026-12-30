<img src="docs/icon.png" alt="" width="96" align="right">

# Paillasson

*Entre, c'est ouvert.* — *Come in, it's open.*

Un launcher Android minimal, fait pour un seul usage : **une page d'accueil en grille avec des
widgets et des icônes posés librement, et un tiroir d'applications de A à Z.** Rien d'autre :
pas de dock, pas de dossiers, pas de flux, pas de recherche web.

Il remplace [Neo Launcher](https://github.com/NeoApplications/Neo-Launcher), dont seule une
petite partie des fonctions servait. Le code n'est pas basé sur Launcher3 : il est assez petit
pour être maintenu seul.

## Ce qu'il fait

| | |
|---|---|
| **Accueil** | une seule page, grille réglable (7 × 14 par défaut), libellés au choix, sans dock, verrouillable |
| **Widgets** | ajout (toucher : première place libre ; appui long : glisser à l'endroit voulu), déplacement, redimensionnement par poignées, crayon pour reconfigurer (Android 12+) |
| **Tiroir** | liste A → Z, 5 effets d'ouverture (glissement, glitch, télé cathodique, hyperespace, scanner), apps peu ouvertes depuis le tiroir rendues transparentes (au choix, sans permission), « tout sur une page » sans défilement, colonnes, hauteur des lignes et taille du texte réglables, fond au choix : fond d'écran seul (l'accueil s'efface), fond d'écran et accueil floutés (Android 12+), ou couleur et opacité (transparent par défaut) |
| **Icônes** | packs d'icônes au format ADW/Nova (Arcticons…), pack d'appoint pour les apps absentes du premier pack (Trait d'Union), icône monochrome pour les apps absentes des deux, icône du jour pour les agendas (le numéro change à minuit) quand le pack la propose |
| **Apps** | renommer, changer l'icône (pack, galerie, icône d'origine), masquer (tiroir et accueil) |
| **Épinglage** | « Ajouter à l'écran d'accueil » depuis une app (raccourci ou widget) : posé directement |
| **Sauvegarde** | export / import d'un fichier .json (tout remplacer) ; Seedvault ; widgets restaurés « à réactiver » d'une touche |
| **Gestes** | haut → tiroir · bas → notifications · double-tap → verrouiller · appui long → menu |

Appui long sur une icône : raccourcis de l'app, modifier (nom, icône), masquer, infos,
retirer / désinstaller. Dans le tiroir, appui long puis glisser : l'app se pose où on la lâche. Appui long puis
glisser : déplacer. Appui long sur un widget sans bouger : cadre de redimensionnement.
Appui long sur une zone vide : ajouter un widget, le bouton tiroir, verrouiller l'accueil,
fond d'écran, réglages. Accueil verrouillé : plus rien ne bouge, l'appui long sur une icône
affiche seulement ses raccourcis.

## Réglages

- **Accueil** : colonnes, lignes, taille des icônes, libellés (oui/non, taille du texte),
  widgets pleine largeur, verrouillage, nouvelles apps posées automatiquement.
- **Tiroir** : colonnes, taille des icônes, hauteur des lignes, tout sur une page (les lignes se resserrent,
  puis les icônes rétrécissent si besoin), noms (oui/non, taille du texte),
  effet d'ouverture (Glissement · Glitch · Télé cathodique · Hyperespace · Scanner),
  fond (Fond d'écran · Flouté · Couleur), intensité du flou, couleur et opacité du fond (voile sur le flou),
  apps les plus ouvertes depuis le tiroir mises en avant (les autres deviennent transparentes, réglable).
- **Icônes** : pack d'icônes, pack d'appoint, icône monochrome pour les apps absentes des packs.
  Sans réglage : un agenda montre le numéro du jour quand le pack lui donne une icône datée
  (ligne `<calendar component="…" prefix="calendar_" />` de son `appfilter.xml`, dessins
  `calendar_1` à `calendar_31` ; `calendar_01` est accepté aussi). Une icône choisie à la main reste fixe.
- **Apparence** (menus et réglages ; l'accueil garde le fond d'écran) : thème Système · Clair · Sombre,
  couleur d'accent (Système, c'est-à-dire la couleur du fond d'écran, ou un des 6 accents du kit).
- **Langue** (Android 13+) : Système · Français · English.
- **Mes données** : sauvegarder et restaurer. **L'appli** : À propos.

Les réglages, les menus et l'écran À propos suivent le [kit graphisme](https://github.com/auborddulit/kit-graphisme-app)
commun à mes apps (sous-module `kit-graphisme-app/`). Maquettes validées : [`docs/maquettes/`](docs/maquettes/).

Le double-tap passe par un service d'accessibilité (« Paillasson — verrouillage ») qui ne lit
rien à l'écran. Contrairement à « administrateur de l'appareil », il garde l'empreinte digitale
active au déverrouillage suivant.

## Installer

1. Sur le téléphone, ouvrir **[Releases → latest](../../releases/tag/latest)** et toucher `Paillasson.apk`.
2. Ouvrir **Réglages Paillasson** → « Choisir Paillasson comme écran d'accueil ».
3. Pour le double-tap : « Autoriser le verrouillage par double-tap » → activer le service.

Chaque push sur `main` lance les tests, compile l'APK (GitHub Actions), publie une version
numérotée (`vX.Y.N`, préfixe dans `gradle.properties`) et met à jour `latest`.

### Clé de signature

Secrets GitHub Actions : `KEYSTORE_BASE64` (le `.jks` en base64) et `KEYSTORE_PASSWORD` — les
mêmes que pour les autres apps. `KEY_ALIAS` est facultatif : sans lui, la première clé du
fichier est utilisée. Sans ces secrets, l'APK est signé avec une clé de debug et rien n'est publié.

## Organisation du code

```
app/src/main/java/fr/auborddulit/paillasson/
├─ HomeActivity.kt   relie les modules, sans logique propre
├─ core/      GridMath (calculs de grille, testés), utilitaires
├─ data/      Prefs (réglages), LayoutStore (disposition en JSON), AppRepository
├─ home/      WorkspaceView (grille, gestes, glisser-déposer), AppIconView, ItemMenus
├─ widgets/   hôte de widgets, ajout (WidgetController), cadre de redimensionnement,
│             panneau des widgets (WidgetsPanel), widget à réactiver
├─ pinning/   PinRequestActivity (« Ajouter à l'écran d'accueil » depuis une app)
├─ drawer/    DrawerView
├─ icons/     IconProvider (packs d'icônes), DatedIcons (icône du jour, testé), EditAppActivity (nom, icône),
│             IconPickerActivity
├─ system/    LockService (accessibilité), SystemActions (notifications)
├─ backup/    format de sauvegarde (Backup, testé), export / import (BackupIo)
├─ kit/       éléments du kit graphisme en vues Android (Kit : cartes, lignes, sélecteurs ; Bandeau)
└─ settings/  SettingsActivity, AProposActivity, HiddenAppsActivity, Themes, ColorPickerDialog
```

La disposition est enregistrée dans `layout.json` (fichiers privés de l'app), lisible à la main :

```json
{ "version": 1, "items": [
  { "id": 1, "type": "widget", "x": 0, "y": 5, "w": 5, "h": 6, "widgetId": 42,
    "provider": "org.andstatus.todoagenda/org.andstatus.todoagenda.EventAppWidgetProvider" },
  { "id": 2, "type": "app", "x": 6, "y": 2, "w": 1, "h": 1, "user": 0,
    "component": "org.mozilla.fennec_fdroid/org.mozilla.fenix.HomeActivity" },
  { "id": 3, "type": "drawer", "x": 6, "y": 13, "w": 1, "h": 1 } ] }
```

## Feuille de route

- **v0.1** — accueil, widgets, tiroir, packs d'icônes, gestes ✔
- **v0.2** — réglages d'affichage : libellés, tailles de texte, hauteur des lignes, thème, widgets pleine largeur, verrouillage, ajout auto des apps, fond du tiroir ✔
- **v0.3** — raccourcis et widgets épinglés, apps masquées, renommer une app, choisir son icône (pack, galerie, origine) ✔
- **v0.4** — glisser une app depuis le tiroir et un widget depuis la liste ; export / import JSON, Seedvault, réactivation des widgets après restauration ✔

## Langues / Translations

Paillasson est en **anglais** (langue par défaut) et en **français**. Il suit la langue du
téléphone, ou celle choisie pour lui seul dans Paramètres › Système › Langues › Langues des applis
(Android 13+).

### Translating Paillasson

All texts live in two kinds of files:

- `app/src/main/res/values/strings.xml`: English, the reference;
- `app/src/main/res/values-<lang>/strings.xml`: one per translation (`values-fr` for French,
  `values-de` for German, `values-pt-rBR` for Brazilian Portuguese…).

To add a language:

1. Copy `values/strings.xml` to `values-<lang>/strings.xml` and translate every text. Do not copy
   `app_name` (it is marked `translatable="false"`).
2. Keep the placeholders as they are (`%1$s`, `%1$d`, `%%`) and escape apostrophes (`\'`).
3. Add the language to `app/src/main/res/xml/locales_config.xml` (`<locale android:name="<lang>" />`).
4. Open a pull request. The tests (`TranslationsTest`) check that every text exists, with the same
   placeholders, and that the language is declared; GitHub Actions runs them on each pull request.

When a text is added or changed in English, the same key must be updated in every translation.

## Vie privée

Rien ne sort du téléphone : Paillasson n'a pas la permission d'accéder à Internet.

## Licence

GPL-3.0, voir [LICENSE](LICENSE). Icône au trait pour [Arcticons](https://github.com/Arcticons-Team/Arcticons) :
[`branding/arcticons/paillasson.svg`](branding/arcticons/paillasson.svg). Kit graphisme sous MIT, police Outfit sous
SIL Open Font License 1.1.
