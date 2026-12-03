# 🩺 Dr Send

Un clavier qui t'empêche d'envoyer, quand tu as trop bu, des messages que tu n'assumeras pas le lendemain.

## Comment ça marche

1. Avant de sortir, tu actives le **mode soirée** dans l'appli et tu choisis l'heure de fin (10:00 par défaut).
2. Dans les messageries surveillées (WhatsApp, Messenger, Insta, Snap, Telegram, Signal, SMS, Tinder, Gmail, Teams…), le clavier analyse le texte **à chaque touche**.
3. Si le message touche un **sujet interdit**, s'il y a **trop de corrections** (frappe hésitante) ou si c'est un **gros pavé entre 2 h et 6 h**, le clavier :
   - retire le texte du champ (il n'y a plus rien à envoyer),
   - le range dans « Messages mis de côté »,
   - se met en pause 60 secondes.
4. Le lendemain, tu relis les messages à jeun. Tu peux **copier** ceux que tu assumes, ou les **supprimer**.

Pendant le mode soirée, la liste des sujets interdits et les messages mis de côté sont verrouillés. Pour couper le mode avant l'heure, il faut réussir un **test de calcul mental en 20 secondes**. En cas d'échec, pas de nouvel essai avant 20 minutes.

Tout reste sur le téléphone. Internet sert uniquement à vérifier les mises à jour : aucun message ne quitte l'appareil.

## Mise à jour automatique

- À chaque ouverture, au plus une fois par jour, l'appli lit un fichier `version.json` en ligne. Il y a aussi un bouton « Vérifier maintenant ».
- S'il existe une version plus récente, elle propose de l'installer. Elle télécharge l'APK, **vérifie son empreinte SHA-256**, puis l'installe.
- Android refuse toute mise à jour qui n'est pas signée avec la même clé : quelqu'un qui pirate ton serveur ne peut pas pousser une fausse version.
- La première fois, Android demande d'autoriser Dr Send à « installer des applis inconnues ». Sur Android 12 et plus, les mises à jour suivantes peuvent ensuite s'installer sans confirmation.

Avec GitHub (voir plus bas), tout est automatique : l'adresse du `version.json` pointe vers la dernière release du dépôt. **Le dépôt doit être public**, sinon le téléphone ne peut pas télécharger les releases.

Si tu publies un jour sur le Play Store, supprime ce mécanisme : le Play Store gère les mises à jour lui-même et interdit l'auto-installation d'APK.

## Compiler avec GitHub Actions

Le fichier `.github/workflows/build.yml` compile l'appli sur les serveurs de GitHub. Pas besoin d'Android Studio.

| Ce que tu fais | Ce que GitHub fait |
|---|---|
| Push sur `main` | Compile l'APK et le met dans l'onglet **Actions** › le build › *Artifacts* |
| Push d'un tag `v0.2`, `v0.3`… | Compile, puis publie une **Release** avec l'APK et le `version.json`. Les téléphones la reçoivent en mise à jour auto. |

Le numéro de version est calculé tout seul : le nom vient du tag, le code du numéro de build.

### 1. Créer la clé de signature (une seule fois)

Toutes les versions doivent être signées avec **la même clé**. Sinon, Android refuse la mise à jour. Sur un ordinateur avec Java :

```bash
keytool -genkeypair -v -keystore gardefou.jks -alias gardefou \
  -keyalg RSA -keysize 4096 -validity 10000
base64 -w0 gardefou.jks > gardefou.jks.b64     # sur Mac : base64 -i gardefou.jks -o gardefou.jks.b64
```

⚠️ Garde `gardefou.jks` et son mot de passe en lieu sûr, et ne les committe jamais. Si tu les perds, tes utilisateurs devront désinstaller l'appli pour passer à la nouvelle clé.

### 2. Ajouter les secrets dans GitHub

Dans le dépôt : **Settings › Secrets and variables › Actions › New repository secret**

| Secret | Valeur |
|---|---|
| `KEYSTORE_BASE64` | le contenu de `gardefou.jks.b64` |
| `KEYSTORE_PASSWORD` | le mot de passe du keystore |
| `KEY_ALIAS` | `gardefou` |
| `KEY_PASSWORD` | le mot de passe de la clé (souvent le même) |

Sans ces secrets, GitHub compile quand même un APK **de test**. Tu peux l'installer, mais la mise à jour auto ne marchera pas avec lui.

### 3. Publier une version

```bash
git tag -a v0.2 -m "Nouveaux sujets interdits"
git push origin v0.2
```

Le message du tag sert de note de mise à jour dans l'appli.

## Installer sur le téléphone

1. Télécharge l'APK depuis la dernière **Release** du dépôt, sur ton téléphone.
2. Ouvre-le et autorise l'installation depuis ton navigateur.
3. Dans l'appli : « Activer Dr Send dans les réglages », puis « Choisir Dr Send comme clavier ».

Ensuite, les nouvelles versions arrivent toutes seules.

## Filtres

**11 sujets** (près de 270 expressions), chacun activable séparément : 💔 Ex & nostalgie, ❤️ Déclarations, 🌙 Plans de dernière minute, 🔥 Messages osés, 🤬 Insultes & clashs, 🧨 Règlements de comptes, 🤫 Confessions & secrets, 💼 Boulot, 💸 Argent & paris, 🍺 Aveux d'ivresse, 👪 Famille.

**7 comportements** : 📸 photos intimes (IA, voir plus bas), 📢 MAJUSCULES, ❗ ponctuation excessive (« ???!!! »), 🥺 lettres étirées (« bébééééé »), ✍️ frappe hésitante, 🌌 pavé nocturne (1 h–6 h), 🔁 messages en rafale (plus de 5 en 10 min dans la même appli).

**📸 Photos intimes (IA embarquée).** Pendant le mode soirée, quand une messagerie surveillée est à l'écran (ou la galerie ou l'appareil photo ouverts depuis elle), Dr Send fait une capture d'écran toutes les 1,5 s environ si l'écran a changé. Il la fait analyser par une IA qui tourne sur le téléphone. S'il repère de la nudité (score ≥ 75 %), il fait « Retour » : l'aperçu d'envoi se ferme. Les captures ne sont jamais enregistrées ni envoyées.
- Modèle : [Yahoo open_nsfw](https://github.com/yahoo/open_nsfw), version TensorFlow Lite de [open_nsfw_android](https://github.com/devzwy/open_nsfw_android). Il pèse environ 23 Mo. Voir `assets/nsfw-model-LICENSE.txt`.
- Il faut Android 11 ou plus, et activer le service d'accessibilité « Dr Send · Filtre photos ». Sur Android 13 et plus, comme l'appli n'est pas installée depuis le Play Store : Infos de l'appli › ⋮ › « Autoriser les paramètres restreints ».
- Le filtre agit aussi sur une photo intime **reçue** affichée en grand. L'IA n'est pas parfaite : elle peut se tromper dans les deux sens.

Tu peux aussi ajouter tes propres expressions (le prénom de ton ex, par exemple). La liste complète est dans `Filters.kt`.

## Icône

Les deux yeux sceptiques (noir sur blanc) sont dessinés en vectoriel (`res/drawable/ic_launcher_*.xml`). La source modifiable est `tools/icon.svg`.

## Fichiers

- `DrSendKeyboardService.kt` : le clavier AZERTY et la logique de blocage
- `MessageFilter.kt` : les règles (mots-clés, frappe hésitante, heure)
- `Theme.kt` : couleurs et thème clair / sombre
- `Prefs.kt` : stockage local, applis surveillées, mots-clés par défaut
- `MainActivity.kt` : l'écran principal en Jetpack Compose (Material 3)
- `Updater.kt` + `UpdateReceiver.kt` : la mise à jour automatique
- `tools/publier_mise_a_jour.sh` : génère le `version.json` d'une nouvelle version
- `.github/workflows/build.yml` : la compilation et la publication sur GitHub

## Limites connues (v0.1)

- **Contournable** : tu peux toujours repasser sur ton clavier normal avec le bouton 🌐. La v2 utiliserait un service d'accessibilité pour le détecter et bloquer le bouton Envoyer.
- Le clavier ne sait pas **à qui** tu écris. La v2 pourrait lire le nom du contact (via l'accessibilité) pour une liste noire « ex / boss ».
- Pas de dictée vocale, de GIF, d'emojis ni d'autocorrection.
- Les mots-clés sont une simple liste. Un petit modèle d'IA local pourrait reconnaître le ton (déclaration, insulte, nostalgie) au lieu de mots exacts.
