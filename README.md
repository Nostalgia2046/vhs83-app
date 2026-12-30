# VHS83, l'appli Android

## Changer le programme
L'appli lit `seance.json`, à la racine de ce dépôt (il doit être **public** et s'appeler `Nostalgia2046/vhs83-app`, branche `main`). Modifie le fichier sur GitHub : l'appli le relit à chaque ouverture, au bout de quelques minutes au plus tard. Personne n'a besoin de réinstaller l'appli.

`statut` accepte trois valeurs :

* `annonce` : les films s'affichent (modèle complet dans `exemples/seance-annonce.json`)
* `relache` : « Relâche ce dimanche », et pas de rappel ce jour là
* `bientot` : « Programme bientôt dévoilé »

`date` s'écrit année, mois, jour : `2027-01-03`. Sans aftershow, mets `null`.

## Fabriquer une nouvelle version
1. Une seule fois : Settings, Secrets and variables, Actions. Ajoute `CLE_BASE64` (contenu de `cle_base64.txt`) et `CLE_PASSE` (contenu de `passe.txt`).
2. Onglet Actions, « Fabriquer l'appli », Run workflow, avec le numéro de version.
3. Le fichier `vhs83.apk` arrive dans Releases.

**La clé ne doit jamais être mise dans ce dépôt.** Sans elle, plus aucune mise à jour possible : il faudrait désinstaller et réinstaller l'appli.

## Où est quoi
* `app/assets/index.html` : accueil, club, réglages
* `app/assets/salle.js` : ce que l'appli ajoute au salon CyTube
* `app/java` : la partie Android
